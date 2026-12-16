/*! ******************************************************************************
 *
 * Pentaho
 *
 * Copyright (C) 2024 - 2026 by Pentaho Canada Inc. : http://www.pentaho.com
 *
 * Use of this software is governed by the Business Source License included
 * in the LICENSE.TXT file.
 *
 * Change Date: 2030-06-15
 ******************************************************************************/



package org.pentaho.reporting.engine.classic.core.states.crosstab;

import org.pentaho.reporting.engine.classic.core.DataRow;
import org.pentaho.reporting.engine.classic.core.InvalidReportStateException;
import org.pentaho.reporting.engine.classic.core.states.ReportStateKey;
import org.pentaho.reporting.libraries.base.util.ObjectUtilities;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Computed structural data of a crosstab. It basically contains the full dataset of the column axis, which then allows
 * us to inject artificial rows into the dataset.
 * <p/>
 * This mode uses the order in which elements occur in the datastream as normalized order of dimension elements, and if
 * there is ambiguity, it sorts elements by their natural order as well.
 * <p/>
 * We have the assumption, that the data is already pre-sorted in some way and that all rows are given in that order. We
 * assume that all items are comparable and that the items are sorted according to the natural order of the key. This
 * mode is intended to be used for raw-data crosstabs only. It consumes less memory than the ordered merge.
 *
 * @author Thomas Morgner
 */
public class SortedMergeCrosstabSpecification implements CrosstabSpecification {
  private ArrayList<Object[]> entries;
  private ArrayList<DimensionNode> currentRow;
  private DimensionNode rootNode;
  private HashMap<DimensionNode, DimensionNode> existingNodes;

  private String[] columnSet;
  private String[] rowSet;
  private ReportStateKey key;
  private int rowCount;

  public SortedMergeCrosstabSpecification( final ReportStateKey key, final String[] dimensionColumnSet,
      final String[] rowColumnSet ) {
    if ( key == null ) {
      throw new NullPointerException();
    }
    if ( dimensionColumnSet == null ) {
      throw new NullPointerException();
    }

    this.key = key;
    // todo: Make sure we allow an empty column set. This may produce funny crosstabs, but it must not fail hard.
    this.columnSet = dimensionColumnSet.clone();
    this.rowSet = rowColumnSet.clone();
    this.entries = new ArrayList<Object[]>();

    this.currentRow = new ArrayList<DimensionNode>();
    this.existingNodes = new HashMap<DimensionNode, DimensionNode>();
    this.rootNode = new DimensionNode( new Object[0], -1 );
    this.rowCount = -1;
  }

  public int indexOf( final int start, final Object[] key ) {
    if ( key == null ) {
      throw new NullPointerException();
    }
    if ( start < 0 ) {
      throw new IndexOutOfBoundsException();
    }

    final int size = entries.size();
    for ( int i = start; i < size; i++ ) {
      final Object[] objects = entries.get( i );
      if ( ObjectUtilities.equalArray( key, objects ) ) {
        return i;
      }
    }
    return -1;
  }

  public String[] getColumnDimensionNames() {
    return columnSet.clone();
  }

  public String[] getRowDimensionNames() {
    return rowSet.clone();
  }

  public ReportStateKey getKey() {
    return key;
  }

  public void startRow() {
    currentRow.clear();
    rowCount += 1;
  }

  public void endRow() {
    boolean modified = false;
    if ( currentRow.size() > 0 ) {
      for ( int i = 1; i < currentRow.size(); i++ ) {
        final DimensionNode dimensionNode = currentRow.get( i );
        if ( dimensionNode.addParent( currentRow.get( i - 1 ) ) ) {
          modified = true;
        }
      }
      if ( currentRow.get( 0 ).addParent( rootNode ) ) {
        modified = true;
      }
    }

    if ( modified ) {
      for ( final DimensionNode node : existingNodes.keySet() ) {
        node.rebalance();
      }
    }
  }

  public void endCrosstab() {
    final DimensionNode[] dimensionNodes = existingNodes.keySet().toArray( new DimensionNode[existingNodes.size()] );
    Arrays.sort( dimensionNodes );

    this.entries.clear();
    for ( final DimensionNode node : followRows( dimensionNodes ) ) {
      this.entries.add( node.getData() );
    }
  }

  /**
   * Moves columns that a row has in another order. The distance from the root does not know all rows: a node only keeps
   * the links from its farthest parents, and a later row can move one of the others behind it. A row with such columns
   * would not find its place for a value when the report is printed. Columns that are in the order of all rows stay
   * exactly as they are.
   */
  private static List<DimensionNode> followRows( final DimensionNode[] nodes ) {
    final HashMap<DimensionNode, Integer> positions = new HashMap<DimensionNode, Integer>();
    for ( int i = 0; i < nodes.length; i++ ) {
      positions.put( nodes[i], i );
    }
    final int[] waitingFor = new int[nodes.length];
    for ( final DimensionNode node : nodes ) {
      for ( final DimensionNode follower : node.getFollowers() ) {
        waitingFor[positions.get( follower )] += 1;
      }
    }

    // the first column that has all the columns before it in place, again and again
    final PriorityQueue<Integer> ready = new PriorityQueue<Integer>();
    for ( int i = 0; i < nodes.length; i++ ) {
      if ( waitingFor[i] == 0 ) {
        ready.add( i );
      }
    }
    final ArrayList<DimensionNode> ordered = new ArrayList<DimensionNode>( nodes.length );
    while ( ready.isEmpty() == false ) {
      final DimensionNode node = nodes[ready.poll()];
      ordered.add( node );
      for ( final DimensionNode follower : node.getFollowers() ) {
        final int position = positions.get( follower );
        waitingFor[position] -= 1;
        if ( waitingFor[position] == 0 ) {
          ready.add( position );
        }
      }
    }
    if ( ordered.size() < nodes.length ) {
      throw conflict( inLoop( nodes, waitingFor ) );
    }
    return ordered;
  }

  /** One of the columns that wait for each other, not one that only comes after them. */
  private static DimensionNode inLoop( final DimensionNode[] nodes, final int[] waitingFor ) {
    final HashMap<DimensionNode, DimensionNode> before = new HashMap<DimensionNode, DimensionNode>();
    DimensionNode current = null;
    for ( int i = 0; i < nodes.length; i++ ) {
      if ( waitingFor[i] > 0 ) {
        for ( final DimensionNode follower : nodes[i].getFollowers() ) {
          before.put( follower, nodes[i] );
        }
        current = nodes[i];
      }
    }
    // each of them has another one before it, so going back ends in a loop
    final HashSet<DimensionNode> seen = new HashSet<DimensionNode>();
    while ( seen.add( current ) ) {
      current = before.get( current );
    }
    return current;
  }

  /** The rows contradict each other about a column. */
  static InvalidReportStateException conflict( final DimensionNode node ) {
    return new InvalidReportStateException( "The rows of this crosstab have its columns in different orders, for example "
        + "the column " + Arrays.toString( node.getData() )
        + ". Sort the query by the row fields and then by the column fields, or let the crosstab sort its data." );
  }

  public void add( final DataRow dataRow ) {
    if ( columnSet.length == 0 ) {
      return;
    }

    final Object[] newKey = new Object[columnSet.length];
    for ( int i = 0; i < columnSet.length; i++ ) {
      final String columnName = columnSet[i];
      newKey[i] = dataRow.get( columnName );
    }

    if ( currentRow.isEmpty() == false ) {
      final DimensionNode node = currentRow.get( currentRow.size() - 1 );
      if ( Arrays.equals( node.getData(), newKey ) ) {
        return;
      }
    }

    final DimensionNode node = createUniqueNode( newKey );
    if ( currentRow.contains( node ) ) {
      throw new InvalidReportStateException( "Unsorted column dimension data within a single row-dimension instance." );
    }
    currentRow.add( node );
  }

  private DimensionNode createUniqueNode( final Object[] data ) {
    final DimensionNode dimensionNode = new DimensionNode( data, rowCount );
    final DimensionNode existing = existingNodes.get( dimensionNode );
    if ( existing != null ) {
      return existing;
    }

    existingNodes.put( dimensionNode, dimensionNode );
    return dimensionNode;
  }

  public int size() {
    return entries.size();
  }

  public Object[] getKeyAt( final int column ) {
    final Object[] data = entries.get( column );
    return data.clone();
  }
}

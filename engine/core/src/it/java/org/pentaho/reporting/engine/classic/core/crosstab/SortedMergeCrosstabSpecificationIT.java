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



package org.pentaho.reporting.engine.classic.core.crosstab;

import junit.framework.TestCase;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.InvalidReportStateException;
import org.pentaho.reporting.engine.classic.core.ReportProcessingException;
import org.pentaho.reporting.engine.classic.core.states.crosstab.CrosstabSpecification;
import org.pentaho.reporting.engine.classic.core.util.TypedTableModel;

import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

public class SortedMergeCrosstabSpecificationIT extends TestCase {
  public SortedMergeCrosstabSpecificationIT() {
  }

  public SortedMergeCrosstabSpecificationIT( final String name ) {
    super( name );
  }

  public void setUp() throws Exception {
    ClassicEngineBoot.getInstance().start();
  }

  public void testMinimalSpecification() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R0", "C0", 1 );
    model.addRow( "R1", "C1", 2 );
    model.addRow( "R2", "C2", 3 );
    model.addRow( "R3", "C3", 4 );

    final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
    assertEquals( 4, crosstabSpecification.size() );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C0" }, crosstabSpecification.getKeyAt( 0 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C1" }, crosstabSpecification.getKeyAt( 1 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C2" }, crosstabSpecification.getKeyAt( 2 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C3" }, crosstabSpecification.getKeyAt( 3 ) );
  }

  public void testCompleteLateSpecification() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R0", "C0", 1 );
    model.addRow( "R1", "C1", 2 );
    model.addRow( "R2", "C2", 3 );
    model.addRow( "R3", "C3", 4 );
    model.addRow( "R4", "C3", 4 );
    model.addRow( "R4", "C2", 4 );
    model.addRow( "R4", "C1", 4 );
    model.addRow( "R4", "C0", 4 );

    final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
    assertEquals( 4, crosstabSpecification.size() );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C0" }, crosstabSpecification.getKeyAt( 3 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C1" }, crosstabSpecification.getKeyAt( 2 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C2" }, crosstabSpecification.getKeyAt( 1 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C3" }, crosstabSpecification.getKeyAt( 0 ) );
  }

  public void testOverlappingSpecification() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R0", "C0", 4 );
    model.addRow( "R0", "C1", 4 );
    model.addRow( "R1", "C1", 4 );
    model.addRow( "R1", "C2", 4 );
    model.addRow( "R2", "C0", 5 );
    model.addRow( "R2", "C2", 5 );

    final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
    assertEquals( 3, crosstabSpecification.size() );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C0" }, crosstabSpecification.getKeyAt( 0 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C1" }, crosstabSpecification.getKeyAt( 1 ) );
    CrosstabTestUtil.assertEqualsArray( new Object[] { "C2" }, crosstabSpecification.getKeyAt( 2 ) );
  }

  public void testConflictingSpecification() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R4", "C3", 4 );
    model.addRow( "R4", "C2", 4 );
    model.addRow( "R4", "C1", 4 );
    model.addRow( "R4", "C0", 4 );
    model.addRow( "R5", "C0", 5 );
    model.addRow( "R5", "C1", 5 );
    model.addRow( "R5", "C2", 5 );
    model.addRow( "R5", "C3", 5 );

    try {
      final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
      fail();
    } catch ( InvalidReportStateException rse ) {
      // good catch ..
    }
  }

  /**
   * CWBA-436: rows that do not share all columns. Checking for loops along every path through the columns took hours
   * for this model; it runs in a thread of its own, as nothing stops it.
   */
  public void testManyColumnsWithEmptyCells() throws Exception {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    final Random random = new Random( 7 );
    final int columns = 200;
    for ( int row = 0; row < 8; row++ ) {
      for ( int column = 0; column < columns; column++ ) {
        // one row has them all, last: the others only have some of them
        if ( row == 7 || random.nextBoolean() ) {
          model.addRow( "R" + row, String.format( "C%03d", column ), 1 );
        }
      }
    }

    final AtomicReference<CrosstabSpecification> result = new AtomicReference<CrosstabSpecification>();
    final Thread thread = new Thread( new Runnable() {
      public void run() {
        try {
          result.set( CrosstabTestUtil.fillSortedCrosstabSpec( model ) );
        } catch ( ReportProcessingException e ) {
          throw new IllegalStateException( e );
        }
      }
    } );
    thread.setDaemon( true );
    thread.start();
    thread.join( 60000 );

    final CrosstabSpecification crosstabSpecification = result.get();
    assertNotNull( "The columns are in order within a minute", crosstabSpecification );
    assertEquals( columns, crosstabSpecification.size() );
    for ( int column = 0; column < columns; column++ ) {
      CrosstabTestUtil.assertEqualsArray( new Object[] { String.format( "C%03d", column ) }, crosstabSpecification
          .getKeyAt( column ) );
    }
  }

  /** A loop is also found when it goes through columns that only some of the rows have. */
  public void testConflictAcrossRowsWithEmptyCells() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R0", "C0", 1 );
    model.addRow( "R0", "C1", 1 );
    model.addRow( "R1", "C1", 1 );
    model.addRow( "R1", "C2", 1 );
    model.addRow( "R2", "C2", 1 );
    model.addRow( "R2", "C0", 1 );

    try {
      CrosstabTestUtil.fillSortedCrosstabSpec( model );
      fail();
    } catch ( InvalidReportStateException rse ) {
      // good catch ..
    }
  }

  /**
   * CWBA-436: the third row moves C4 behind C6, although the first row has C4 before C6. The first row's value for C6
   * then had no place of its own.
   */
  public void testLaterRowMovesColumn() throws ReportProcessingException {
    assertColumnsInOrderOfRows( new int[][] { { 4, 6 }, { 3, 5, 6 }, { 0, 1, 2, 4 } }, 7 );
  }

  public void testColumnsFollowRowsWithEmptyCells() throws ReportProcessingException {
    final Random random = new Random( 7 );
    for ( int run = 0; run < 200; run++ ) {
      final int columns = 5 + random.nextInt( 30 );
      final int[][] rows = new int[2 + random.nextInt( 10 )][];
      for ( int row = 0; row < rows.length; row++ ) {
        final int[] all = new int[columns];
        int count = 0;
        for ( int column = 0; column < columns; column++ ) {
          if ( random.nextInt( 3 ) == 0 ) {
            all[count++] = column;
          }
        }
        rows[row] = Arrays.copyOf( all, count );
      }
      assertColumnsInOrderOfRows( rows, -1 );
    }
  }

  /** Every row finds its columns from left to right, as the padding looks for them. */
  private void assertColumnsInOrderOfRows( final int[][] rows, final int columns ) throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    for ( int row = 0; row < rows.length; row++ ) {
      for ( final int column : rows[row] ) {
        model.addRow( "R" + row, String.format( "C%02d", column ), 1 );
      }
    }

    final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
    if ( columns >= 0 ) {
      assertEquals( columns, crosstabSpecification.size() );
    }
    for ( int row = 0; row < rows.length; row++ ) {
      int position = 0;
      for ( final int column : rows[row] ) {
        position = crosstabSpecification.indexOf( position, new Object[] { String.format( "C%02d", column ) } );
        assertTrue( "Row " + row + " has column " + column + " in its place", position >= 0 );
        position += 1;
      }
    }
  }

  /**
   * The first row has C4 before C6, the last one C6 before C4, and neither the distances nor the loop check see it: the
   * link from C4 to C6 was dropped by then.
   */
  public void testConflictWithADroppedLink() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    final String[][] rows = { { "C4", "C6" }, { "C3", "C5", "C6" }, { "C6", "C4" } };
    for ( int row = 0; row < rows.length; row++ ) {
      for ( final String column : rows[row] ) {
        model.addRow( "R" + row, column, 1 );
      }
    }
    try {
      CrosstabTestUtil.fillSortedCrosstabSpec( model );
      fail();
    } catch ( InvalidReportStateException rse ) {
      assertTrue( rse.getMessage(), rse.getMessage().contains( "in different orders" ) );
      assertTrue( rse.getMessage(), rse.getMessage().contains( "[C4]" ) || rse.getMessage().contains( "[C6]" ) );
    }
  }

  /** Columns that were in the order of all rows keep their places, also where that is not the natural order. */
  public void testOrderWithoutConflictStays() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R0", "C0", 1 );
    model.addRow( "R0", "C1", 1 );
    model.addRow( "R0", "C2", 1 );
    model.addRow( "R1", "C5", 1 );
    model.addRow( "R1", "C6", 1 );

    final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
    final String[] expected = { "C0", "C5", "C1", "C6", "C2" };
    assertEquals( expected.length, crosstabSpecification.size() );
    for ( int i = 0; i < expected.length; i++ ) {
      CrosstabTestUtil.assertEqualsArray( new Object[] { expected[i] }, crosstabSpecification.getKeyAt( i ) );
    }
  }

  public void testDiagonalMasterDatarow() throws ReportProcessingException {
    final TypedTableModel model = new TypedTableModel( new String[] { "Rows", "Cols", "Data" } );
    model.addRow( "R0", "C0", 1 );
    model.addRow( "R1", "C1", 2 );
    model.addRow( "R2", "C2", 3 );
    model.addRow( "R3", "C3", 4 );

    final String[][] validateData =
        new String[][] { { "R0", "C0" }, { "R0", "C1" }, { "R0", "C2" }, { "R0", "C3" }, { "R1", "C0" },
          { "R1", "C1" }, { "R1", "C2" }, { "R1", "C3" }, { "R2", "C0" }, { "R2", "C1" }, { "R2", "C2" },
          { "R2", "C3" }, { "R3", "C0" }, { "R3", "C1" }, { "R3", "C2" }, { "R3", "C3" }, };

    final CrosstabSpecification crosstabSpecification = CrosstabTestUtil.fillSortedCrosstabSpec( model );
    final int itCount = CrosstabTestUtil.advanceCrosstab( crosstabSpecification, model, validateData );
    assertEquals( 16, itCount );
  }

}

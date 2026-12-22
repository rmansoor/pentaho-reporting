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

package org.pentaho.reporting.engine.classic.core.states.datarow;

import org.junit.Before;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.SubReport;
import org.pentaho.reporting.engine.classic.core.TableDataFactory;
import org.pentaho.reporting.engine.classic.core.elementfactory.MessageFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.HtmlReportUtil;

import javax.swing.table.DefaultTableModel;
import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertTrue;

/**
 * CWBA-531: a sub-report's export reaches the parent under the export's name (SubReport#addExportParameter), and
 * still under the sub-report's own column name, which reports may rely on.
 */
public class SubReportExportNamesTest {
  @Before
  public void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  private static MessageFieldElementFactory message( String format ) {
    MessageFieldElementFactory f = new MessageFieldElementFactory();
    f.setFormatString( format );
    f.setMinimumWidth( 400f );
    f.setMinimumHeight( 12f );
    return f;
  }

  /** Product lines in the details; an inline sub-report in each row imports NAME as LINE and exports it as {@code outer}. */
  private static String run( String outer, String footer ) throws Exception {
    DefaultTableModel lines = new DefaultTableModel( new Object[] { "NAME" }, 0 );
    for ( String n : new String[] { "Classic Cars", "Planes", "Motorcycles" } ) {
      lines.addRow( new Object[] { n } );
    }
    DefaultTableModel one = new DefaultTableModel( new Object[] { "X" }, 0 );
    one.addRow( new Object[] { "x" } );
    TableDataFactory data = new TableDataFactory();
    data.addTable( "lines", lines );
    data.addTable( "one", one );

    MasterReport report = new MasterReport();
    report.setDataFactory( data );
    report.setQuery( "lines" );
    SubReport sub = new SubReport();
    sub.setQuery( "one" );
    sub.addInputParameter( "NAME", "LINE" );
    sub.addExportParameter( outer, "LINE" );
    report.getItemBand().addElement( sub );
    report.getReportFooter().addElement( message( footer ).createElement() );
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    HtmlReportUtil.createStreamHTML( report, out );
    return out.toString( "UTF-8" );
  }

  @Test
  public void theParentReadsTheExportUnderItsOwnName() throws Exception {
    String html = run( "LAST", "last=$(LAST) line=$(LINE)" );
    assertTrue( html, html.contains( "last=Motorcycles" ) );
  }

  @Test
  public void theSubReportsNameStillWorks() throws Exception {
    String html = run( "LAST", "last=$(LAST) line=$(LINE)" );
    assertTrue( html, html.contains( "line=Motorcycles" ) );
    // and an export that keeps its name works as before
    String same = run( "LINE", "line=$(LINE)" );
    assertTrue( same, same.contains( "line=Motorcycles" ) );
  }
}

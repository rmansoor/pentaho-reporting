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


package org.pentaho.reporting.engine.classic.core.modules.output.table.base;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.Before;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.Element;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.TableDataFactory;
import org.pentaho.reporting.engine.classic.core.elementfactory.NumberFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.elementfactory.TextFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.modules.output.table.csv.CSVReportUtil;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.HtmlReportUtil;
import org.pentaho.reporting.engine.classic.core.modules.output.table.rtf.RTFReportUtil;
import org.pentaho.reporting.engine.classic.core.modules.output.table.xls.ExcelReportUtil;
import org.pentaho.reporting.engine.classic.core.style.TextStyleKeys;
import org.pentaho.reporting.engine.classic.core.style.WhitespaceCollapse;
import org.pentaho.reporting.engine.classic.core.util.TypedTableModel;

import java.awt.geom.Point2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * A value that is wider than its field is broken over several lines. An export that writes the lines as one value must
 * not put a space where a line ends inside a word or number: 202 was written as 20 2 (CWBA-453).
 */
public class BrokenWordExportTest {
  /**
   * From much too narrow to wide enough; where a value breaks depends on the fonts of the computer. Every field has room
   * for one character: the engine cuts a word it can't break.
   */
  private static final int[] WIDTHS = { 12, 16, 20, 25, 30, 40, 60, 200 };

  @Before
  public void setUp() {
    ClassicEngineBoot.getInstance().start();
  }

  private static MasterReport report( Object value, float width, WhitespaceCollapse collapse ) {
    TypedTableModel data = new TypedTableModel( new String[] { "V" }, new Class[] { value.getClass() } );
    data.addRow( value );
    TextFieldElementFactory f = new TextFieldElementFactory();
    if ( value instanceof Number ) {
      f = new NumberFieldElementFactory();
      ( (NumberFieldElementFactory) f ).setFormatString( "#,##0.00" );
    }
    f.setFieldname( "V" );
    f.setAbsolutePosition( new Point2D.Float( 0, 0 ) );
    f.setMinimumWidth( width );
    f.setMinimumHeight( 12f );
    f.setDynamicHeight( true );
    Element field = f.createElement();
    if ( collapse != null ) {
      field.getStyle().setStyleProperty( TextStyleKeys.WHITE_SPACE_COLLAPSE, collapse );
    }
    MasterReport report = new MasterReport();
    report.setDataFactory( new TableDataFactory( "q", data ) );
    report.setQuery( "q" );
    report.getItemBand().addElement( field );
    return report;
  }

  private static String csv( MasterReport report ) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    CSVReportUtil.createCSV( report, out, "UTF-8" );
    String s = out.toString( "UTF-8" ).replace( "\r\n", "\n" ).trim();
    return s.startsWith( "\"" ) ? s.substring( 1, s.length() - 1 ) : s;
  }

  private static Cell xlsx( MasterReport report ) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ExcelReportUtil.createXLSX( report, out );
    return WorkbookFactory.create( new ByteArrayInputStream( out.toByteArray() ) ).getSheetAt( 0 ).getRow( 0 ).getCell( 0 );
  }

  private static String rtf( MasterReport report ) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    RTFReportUtil.createRTF( report, out );
    return out.toString( "ISO-8859-1" );
  }

  private static String html( MasterReport report ) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    HtmlReportUtil.createStreamHTML( report, out );
    return out.toString( "UTF-8" );
  }

  @Test
  public void aNumberHasNoSpaces() throws Exception {
    for ( WhitespaceCollapse collapse : new WhitespaceCollapse[] { null, WhitespaceCollapse.COLLAPSE, WhitespaceCollapse.PRESERVE } ) {
      for ( int width : WIDTHS ) {
        String what = width + " points wide, " + collapse;
        assertEquals( what, "1,234,567.50", csv( report( 1234567.5, width, collapse ) ) );
        assertTrue( what, rtf( report( 1234567.5, width, collapse ) ).contains( "1,234,567.50" ) );
        assertEquals( what, 1234567.5, xlsx( report( 1234567.5, width, collapse ) ).getNumericCellValue(), 0 );
        assertTrue( what, html( report( 1234567.5, width, collapse ) ).replace( "​", "" ).contains( "1,234,567.50" ) );
      }
    }
  }

  @Test
  public void aWordHasNoSpaces() throws Exception {
    for ( int width : WIDTHS ) {
      assertEquals( "S10-ABCDEFGHIJ", csv( report( "S10-ABCDEFGHIJ", width, null ) ) );
      assertEquals( "S10-ABCDEFGHIJ", xlsx( report( "S10-ABCDEFGHIJ", width, null ) ).getStringCellValue() );
      assertTrue( rtf( report( "S10-ABCDEFGHIJ", width, null ) ).contains( "S10-ABCDEFGHIJ" ) );
    }
  }

  @Test
  public void theSpacesBetweenWordsStay() throws Exception {
    for ( int width : WIDTHS ) {
      assertEquals( width + " points wide", "one hundred thousand", csv( report( "one hundred thousand", width, null ) ) );
      assertEquals( width + " points wide", "one hundred thousand", xlsx( report( "one hundred thousand", width, null ) ).getStringCellValue() );
    }
  }

  @Test
  public void aLineBreakInTheTextStaysWhereItIs() throws Exception {
    for ( int width : WIDTHS ) {
      assertEquals( width + " points wide", "ABCDEFGHIJ\nnext", xlsx( report( "ABCDEFGHIJ\nnext", width, null ) ).getStringCellValue() );
      assertEquals( width + " points wide", "ABCDEFGHIJ\nnext", csv( report( "ABCDEFGHIJ\nnext", width, null ) ) );
    }
  }
}

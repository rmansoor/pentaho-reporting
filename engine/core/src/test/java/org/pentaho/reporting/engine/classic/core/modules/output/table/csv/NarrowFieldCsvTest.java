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

package org.pentaho.reporting.engine.classic.core.modules.output.table.csv;

import org.junit.Before;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.TableDataFactory;
import org.pentaho.reporting.engine.classic.core.elementfactory.NumberFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.elementfactory.TextFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.HtmlReportUtil;
import org.pentaho.reporting.engine.classic.core.util.TypedTableModel;

import java.awt.geom.Point2D;
import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

/**
 * A field narrower than one character can't break its value over lines; the engine cuts it and writes "..". CSV isn't
 * laid out as a page and keeps the whole value; exports that show a page, such as HTML, still show what fits (CWBA-471).
 */
public class NarrowFieldCsvTest {
  /** Narrower than any character in any font, and a width at which a letter didn't fit on Linux. */
  private static final float[] NARROW = { 2f, 4f, 8f };

  @Before
  public void setUp() {
    ClassicEngineBoot.getInstance().start();
  }

  private static MasterReport report( Object value, float width ) {
    TypedTableModel data = new TypedTableModel( new String[] { "V" }, new Class[] { value.getClass() } );
    data.addRow( value );
    TextFieldElementFactory f = new TextFieldElementFactory();
    if ( value instanceof Number ) {
      f = new NumberFieldElementFactory();
      ( (NumberFieldElementFactory) f ).setFormatString( "0" );
    }
    f.setFieldname( "V" );
    f.setAbsolutePosition( new Point2D.Float( 0, 0 ) );
    f.setMinimumWidth( width );
    f.setMinimumHeight( 12f );
    f.setDynamicHeight( true );
    MasterReport report = new MasterReport();
    report.setDataFactory( new TableDataFactory( "q", data ) );
    report.setQuery( "q" );
    report.getItemBand().addElement( f.createElement() );
    return report;
  }

  private static String csv( MasterReport report ) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    CSVReportUtil.createCSV( report, out, "UTF-8" );
    String s = out.toString( "UTF-8" ).replace( "\r\n", "\n" ).trim();
    return s.startsWith( "\"" ) ? s.substring( 1, s.length() - 1 ) : s;
  }

  private static String html( MasterReport report ) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    HtmlReportUtil.createStreamHTML( report, out );
    return out.toString( "UTF-8" ).replace( "\u200b", "" );
  }

  @Test
  public void csvKeepsTheWholeValueOfANarrowField() throws Exception {
    for ( float width : NARROW ) {
      assertEquals( width + " points", "1234567", csv( report( 1234567, width ) ) );
      assertEquals( width + " points", "ABCDEFGHIJ", csv( report( "ABCDEFGHIJ", width ) ) );
    }
  }

  @Test
  public void aPageStillShowsOnlyWhatFits() throws Exception {
    // unchanged: the HTML page cuts the value of a field narrower than one character
    assertFalse( html( report( 1234567, 2f ) ).contains( "1234567" ) );
  }

  @Test
  public void aWideFieldIsAsBefore() throws Exception {
    assertEquals( "1234567", csv( report( 1234567, 200f ) ) );
    assertEquals( "ABCDEFGHIJ", csv( report( "ABCDEFGHIJ", 200f ) ) );
  }
}

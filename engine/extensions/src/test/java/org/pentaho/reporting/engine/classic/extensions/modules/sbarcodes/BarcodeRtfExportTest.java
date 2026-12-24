/*! ******************************************************************************
 *
 * Pentaho
 *
 * Copyright (C) 2026 by Pentaho Canada Inc. : http://www.pentaho.com
 *
 * Use of this software is governed by the Business Source License included
 * in the LICENSE.TXT file.
 *
 * Change Date: 2030-06-15
 ******************************************************************************/

package org.pentaho.reporting.engine.classic.extensions.modules.sbarcodes;

import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.Element;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.modules.output.table.rtf.RTFReportUtil;
import org.pentaho.reporting.engine.classic.core.style.ElementStyleKeys;
import org.pentaho.reporting.engine.classic.extensions.modules.sbarcodes.elementfactory.BarcodeElementFactory;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;

/** CWBA-898: a barcode is in the RTF export, as a PNG picture. */
public class BarcodeRtfExportTest {
  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  @Test
  public void aBarcodeIsInTheRtf() throws Exception {
    BarcodeElementFactory factory = new BarcodeElementFactory();
    factory.setContent( "HELIX-898" );
    factory.setType( SimpleBarcodesUtility.BARCODE_CODE128 );
    Element barcode = factory.createElement();
    barcode.getStyle().setStyleProperty( ElementStyleKeys.MIN_WIDTH, 200f );
    barcode.getStyle().setStyleProperty( ElementStyleKeys.MIN_HEIGHT, 50f );
    MasterReport report = new MasterReport();
    report.getReportHeader().addElement( barcode );

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    RTFReportUtil.createRTF( report, out );
    String rtf = out.toString( StandardCharsets.ISO_8859_1 );
    assertEquals( "pictures", 1, rtf.split( "\\\\pict", -1 ).length - 1 );
    assertEquals( "PNG pictures", 1, rtf.split( "\\\\pngblip", -1 ).length - 1 );
  }
}

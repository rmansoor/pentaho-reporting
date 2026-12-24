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

package org.pentaho.reporting.engine.classic.core.modules.output.table.rtf.helper;

import com.lowagie.text.Image;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.pentaho.reporting.engine.classic.core.AttributeNames;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.Element;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.filter.types.ContentType;
import org.pentaho.reporting.engine.classic.core.layout.output.RenderUtility;
import org.pentaho.reporting.engine.classic.core.modules.output.table.rtf.RTFReportUtil;
import org.pentaho.reporting.engine.classic.core.style.ElementStyleKeys;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** CWBA-898: pictures encoded as PNG (charts, barcodes, PNG files) arrive in the RTF file. */
public class RTFImageCacheTest {
  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  static BufferedImage picture() {
    BufferedImage image = new BufferedImage( 40, 20, BufferedImage.TYPE_INT_ARGB );
    Graphics2D g = image.createGraphics();
    g.setColor( Color.BLUE );
    g.fillRect( 0, 0, 30, 20 );
    g.dispose();
    return image;
  }

  /** The number of pictures an RTF document holds, and how many of them are PNG. */
  static int[] pictures( String rtf ) {
    return new int[] { rtf.split( "\\\\pict", -1 ).length - 1, rtf.split( "\\\\pngblip", -1 ).length - 1 };
  }

  @Test
  public void aPngKeepsItsTypeAndItsBytes() throws Exception {
    byte[] png = RenderUtility.encodeImage( picture() );
    assertTrue( RTFImageCache.isPng( png ) );
    Image image = RTFImageCache.rtfImage( png );
    assertEquals( Image.ORIGINAL_PNG, image.getOriginalType() );
    assertArrayEquals( png, image.getOriginalData() );

    assertFalse( RTFImageCache.isPng( null ) );
    assertFalse( RTFImageCache.isPng( new byte[] { (byte) 0x89, 'P', 'N' } ) );
    assertFalse( RTFImageCache.isPng( new byte[] { (byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 0, 0, 0, 0 } ) );
  }

  /** A drawn picture (as charts and barcodes are) and a PNG file both end up in the RTF export. */
  @Test
  public void drawnPicturesAndPngFilesAreInTheRtf() throws Exception {
    MasterReport report = new MasterReport();
    File file = tmp.newFile( "logo.png" );
    assertTrue( ImageIO.write( picture(), "png", file ) );
    Object[] values = { picture(), file.toURI().toURL() };
    for ( int i = 0; i < values.length; i++ ) {
      Element element = new Element();
      element.setElementType( new ContentType() );
      element.setAttribute( AttributeNames.Core.NAMESPACE, AttributeNames.Core.VALUE, values[ i ] );
      element.getStyle().setStyleProperty( ElementStyleKeys.POS_Y, 30f * i );
      element.getStyle().setStyleProperty( ElementStyleKeys.MIN_WIDTH, 40f );
      element.getStyle().setStyleProperty( ElementStyleKeys.MIN_HEIGHT, 20f );
      report.getReportHeader().addElement( element );
    }

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    RTFReportUtil.createRTF( report, out );
    int[] found = pictures( out.toString( StandardCharsets.ISO_8859_1 ) );
    assertEquals( "pictures", 2, found[ 0 ] );
    assertEquals( "PNG pictures", 2, found[ 1 ] );
  }
}

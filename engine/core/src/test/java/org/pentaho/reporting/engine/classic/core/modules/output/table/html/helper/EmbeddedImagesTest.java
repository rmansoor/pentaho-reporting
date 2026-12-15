/*
 * SPDX-License-Identifier: LGPL-2.1-only
 * Copyright (C) 2026 CrossWalk Data and contributors
 */

package org.pentaho.reporting.engine.classic.core.modules.output.table.html.helper;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.pentaho.reporting.engine.classic.core.AttributeNames;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.Element;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.filter.types.ContentType;
import org.pentaho.reporting.engine.classic.core.modules.output.table.base.StreamReportProcessor;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.AllItemsHtmlPrinter;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.StreamHtmlOutputProcessor;
import org.pentaho.reporting.engine.classic.core.style.ElementStyleKeys;
import org.pentaho.reporting.libraries.repository.ContentItem;
import org.pentaho.reporting.libraries.repository.ContentLocation;
import org.pentaho.reporting.libraries.repository.DefaultNameGenerator;
import org.pentaho.reporting.libraries.repository.file.FileRepository;
import org.pentaho.reporting.libraries.repository.stream.StreamRepository;
import org.pentaho.reporting.libraries.xmlns.common.AttributeList;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.Base64;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * CWBA-297: the link filter keeps PNG, JPEG and GIF images embedded as data: addresses, in the src of an img only.
 */
public class EmbeddedImagesTest {

  private static final String XHTML = "http://www.w3.org/1999/xhtml";
  private static final String PNG = "data:image/png;base64,iVBORw0KGgo=";

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  /** The web reports' HTML export and print layout (pentaho-studio-reporting InlineHtml) render this way. */
  @Test
  public void imagesEmbeddedByAnUrlRewriterStayInTheHtml() throws Exception {
    MasterReport report = new MasterReport();
    report.getReportConfiguration().setConfigProperty(
      "org.pentaho.reporting.engine.classic.core.modules.output.table.html.ExternalStyle", "false" );
    int row = 0;
    for ( String format : new String[] { "png", "jpg", "gif" } ) {
      File file = tmp.newFile( "logo." + format );
      assertTrue( format, ImageIO.write( new BufferedImage( 20, 20, BufferedImage.TYPE_INT_RGB ), format, file ) );
      Element image = new Element();
      image.setElementType( new ContentType() );
      image.setAttribute( AttributeNames.Core.NAMESPACE, AttributeNames.Core.VALUE, file.toURI().toURL() );
      image.getStyle().setStyleProperty( ElementStyleKeys.POS_Y, 30f * row++ );
      image.getStyle().setStyleProperty( ElementStyleKeys.MIN_WIDTH, 20f );
      image.getStyle().setStyleProperty( ElementStyleKeys.MIN_HEIGHT, 20f );
      report.getReportHeader().addElement( image );
    }

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ContentLocation page = new StreamRepository( out ).getRoot();
    ContentLocation images = new FileRepository( tmp.newFolder() ).getRoot();
    AllItemsHtmlPrinter printer = new AllItemsHtmlPrinter( report.getResourceManager() );
    printer.setContentWriter( page, new DefaultNameGenerator( page, "index", "html" ) );
    printer.setDataWriter( images, new DefaultNameGenerator( images, "image" ) );
    printer.setUrlRewriter( ( document, image ) -> {
      ContentItem item = (ContentItem) image;
      try ( InputStream in = item.getInputStream() ) {
        return "data:" + item.getMimeType() + ";base64," + Base64.getEncoder().encodeToString( readAll( in ) );
      } catch ( Exception e ) {
        throw new IllegalStateException( e );
      }
    } );
    StreamHtmlOutputProcessor output = new StreamHtmlOutputProcessor( report.getConfiguration() );
    output.setPrinter( printer );
    StreamReportProcessor processor = new StreamReportProcessor( report, output );
    processor.processReport();
    processor.close();

    String html = out.toString( "UTF-8" );
    assertEquals( html, 3, html.split( "<img ", -1 ).length - 1 );
    for ( String type : new String[] { "png", "jpeg", "gif" } ) {
      assertTrue( type + ": " + html, html.contains( "src=\"data:image/" + type + ";base64," ) );
    }
  }

  @Test
  public void onlyWholePngJpegAndGifImagesAreEmbeddedImages() {
    for ( String ok : new String[] { PNG, "data:image/jpeg;base64,/9j/4AA=", "data:image/gif;base64,R0lGODlh" } ) {
      assertTrue( ok, kept( "img", "src", ok ) );
      assertTrue( ok, kept( "IMG", "SRC", ok ) );
    }
    for ( String bad : new String[] { "data:image/svg+xml;base64,PHN2Zz4=", "data:image/svg+xml,<svg onload=alert(1)>",
      "data:text/html;base64,PHNjcmlwdD4=", "data:text/html,<script>alert(1)</script>", "data:,x",
      "data:image/png,<script>alert(1)</script>", "data:image/png;base64,", "data:image/png;base64,iVBO\"onerror=alert(1)",
      "data:image/png;charset=x;base64,iVBORw0KGgo=", "data:image/png,text/html;base64,iVBORw0KGgo=",
      "data:image/webp;base64,UklGRg==", PNG + "#<svg>", PNG + "\n", " " + PNG, "javascript:alert(1)" } ) {
      assertFalse( bad, kept( "img", "src", bad ) );
    }
  }

  @Test
  public void embeddedImagesAreRefusedEverywhereElse() {
    for ( String attribute : LinkFilteringXmlWriter.LINK_ATTRIBUTES ) {
      for ( String tag : new String[] { "a", "area", "iframe", "embed", "object", "script", "input", "form", "body" } ) {
        assertFalse( tag + " " + attribute, kept( tag, attribute, PNG ) );
      }
      assertEquals( "img " + attribute, "src".equals( attribute ), kept( "img", attribute, PNG ) );
    }
    assertFalse( LinkTargets.allowedInOutput( PNG ) );
  }

  private static boolean kept( String tag, String attribute, String value ) {
    AttributeList list = new AttributeList();
    list.setAttribute( XHTML, attribute, value );
    return value.equals( LinkFilteringXmlWriter.filter( tag, list ).getAttribute( XHTML, attribute ) );
  }

  // Java 8 stand-in for InputStream.readAllBytes (helix-10.1 compiles with release 8).
  private static byte[] readAll( InputStream in ) throws java.io.IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    byte[] buffer = new byte[ 8192 ];
    for ( int n; ( n = in.read( buffer ) ) > 0; ) {
      bytes.write( buffer, 0, n );
    }
    return bytes.toByteArray();
  }
}

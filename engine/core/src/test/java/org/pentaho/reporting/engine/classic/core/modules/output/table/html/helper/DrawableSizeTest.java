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
import org.pentaho.reporting.libraries.repository.ContentLocation;
import org.pentaho.reporting.libraries.repository.DefaultNameGenerator;
import org.pentaho.reporting.libraries.repository.file.FileRepository;
import org.pentaho.reporting.libraries.repository.stream.StreamRepository;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * CWBA-539: a drawable with a size of its own, in a larger box (a barcode, say), is drawn into a picture the size of
 * the box. The HTML shows that picture at the box's size: shown at the drawable's own size, it was squashed.
 */
public class DrawableSizeTest {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  /** Like the barcode elements' drawable: a preferred size, and drawn at that size in the top left corner. */
  public static class Fixed {
    public void draw( Graphics2D g, Rectangle2D bounds ) {
      g.setColor( Color.BLACK );
      g.fillRect( 0, 0, 100, 20 );
    }

    public Dimension getPreferredSize() {
      return new Dimension( 100, 20 );
    }

    public boolean isPreserveAspectRatio() {
      return true;
    }
  }

  @Test
  public void aDrawableIsShownAtTheSizeItWasDrawnAt() throws Exception {
    for ( Boolean scale : new Boolean[] { null, Boolean.TRUE } ) {
      MasterReport report = new MasterReport();
      report.getReportConfiguration().setConfigProperty(
        "org.pentaho.reporting.engine.classic.core.modules.output.table.html.ExternalStyle", "false" );
      Element picture = new Element();
      picture.setElementType( new ContentType() );
      picture.setAttribute( AttributeNames.Core.NAMESPACE, AttributeNames.Core.VALUE, new Fixed() );
      picture.getStyle().setStyleProperty( ElementStyleKeys.MIN_WIDTH, 170f );
      picture.getStyle().setStyleProperty( ElementStyleKeys.MIN_HEIGHT, 48f );
      if ( scale != null ) {
        picture.getStyle().setStyleProperty( ElementStyleKeys.SCALE, scale );
        picture.getStyle().setStyleProperty( ElementStyleKeys.KEEP_ASPECT_RATIO, Boolean.TRUE );
      }
      report.getReportHeader().addElement( picture );

      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ContentLocation page = new StreamRepository( out ).getRoot();
      File folder = tmp.newFolder();
      ContentLocation images = new FileRepository( folder ).getRoot();
      AllItemsHtmlPrinter printer = new AllItemsHtmlPrinter( report.getResourceManager() );
      printer.setContentWriter( page, new DefaultNameGenerator( page, "index", "html" ) );
      printer.setDataWriter( images, new DefaultNameGenerator( images, "image" ) );
      StreamHtmlOutputProcessor output = new StreamHtmlOutputProcessor( report.getConfiguration() );
      output.setPrinter( printer );
      StreamReportProcessor processor = new StreamReportProcessor( report, output );
      processor.processReport();
      processor.close();

      String html = out.toString( "UTF-8" );
      Matcher img = Pattern.compile( "<img[^>]*class=\"([^\"]+)\"" ).matcher( html );
      assertTrue( html, img.find() );
      Matcher css = Pattern.compile( "\\." + Pattern.quote( img.group( 1 ) )
        + "\\s*\\{[^}]*width:\\s*([0-9.]+)px;[^}]*height:\\s*([0-9.]+)px" ).matcher( html );
      assertTrue( html, css.find() );
      double shownWidth = Double.parseDouble( css.group( 1 ) );
      double shownHeight = Double.parseDouble( css.group( 2 ) );

      File[] pngs = folder.listFiles( ( d, n ) -> n.endsWith( ".png" ) );
      assertEquals( 1, pngs.length );
      BufferedImage drawn = ImageIO.read( pngs[ 0 ] );
      String what = "scale=" + scale + ": shown " + shownWidth + " x " + shownHeight + ", drawn " + drawn.getWidth()
        + " x " + drawn.getHeight();
      // the picture's proportions are kept: it is the box's, 170 x 48
      assertEquals( what, drawn.getWidth() / (double) drawn.getHeight(), shownWidth / shownHeight, 0.03 );
      assertEquals( what, 170 / 48.0, shownWidth / shownHeight, 0.03 );
    }
  }
}

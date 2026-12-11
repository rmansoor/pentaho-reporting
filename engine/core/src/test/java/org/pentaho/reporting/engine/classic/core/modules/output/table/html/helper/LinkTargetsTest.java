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
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.AttributeNames;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.Element;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.elementfactory.LabelElementFactory;
import org.pentaho.reporting.engine.classic.core.function.formula.QuoteTextFunction;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.HtmlReportUtil;
import org.pentaho.reporting.engine.classic.core.style.ElementStyleKeys;
import org.pentaho.reporting.libraries.xmlns.common.AttributeList;

import java.io.ByteArrayOutputStream;
import java.io.StringWriter;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * CWBA-297: the HTML output writes no link a browser would run. The first two tests are the web Report Designer's
 * (pentaho-studio-reporting LinkTargetsTest), so the two sides keep the same rules.
 */
public class LinkTargetsTest {

  private static final String XHTML = "http://www.w3.org/1999/xhtml";

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  @Test
  public void webAddressesMailPathsAndAnchorsAreAllowed() {
    for ( String ok : new String[] { "https://example.com/a?b=c", "http://example.com", "HTTPS://Example.com",
      "mailto:sales@example.com", "/pentaho/api/repos/:public:Steel%20Wheels:Sales.prpt/generatedContent",
      "report.prpt?region=EMEA", "#top", "?page=2", "../x.html", "path/with:colon/later", "" } ) {
      assertNull( ok, LinkTargets.reason( ok ) );
      assertTrue( ok, LinkTargets.allowedInOutput( ok ) );
    }
  }

  @Test
  public void scriptAndLocalSchemesAreRefusedHoweverTheyAreWritten() {
    for ( String bad : new String[] {
      "javascript:alert(1)", "JavaScript:alert(1)", " javascript:alert(1)", "\tjavascript:alert(1)", "java\tscript:alert(1)",
      "java\nscript:alert(1)", "java\rscript:alert(1)", "\u0000javascript:alert(1)", "java\u0000script:alert(1)",
      "\u200bjavascript:alert(1)", "java\u00adscript:alert(1)", "\ufeffjavascript:alert(1)", "jav&#x09;ascript:alert(1)",
      "jav&#9;ascript:alert(1)", "&#106;avascript:alert(1)", "&#x6A;avascript:alert(1)", "javascript&colon;alert(1)",
      "javascript&#58;alert(1)", "java&Tab;script:alert(1)", "&amp;#106;avascript:alert(1)", "vbscript:msgbox(1)",
      "VBScript:msgbox(1)", "data:text/html,<script>alert(1)</script>", "DATA:text/html;base64,PHNjcmlwdD4=",
      "file:///etc/passwd", "FILE:///C:/Windows/win.ini", "jar:file:/x.jar!/a" } ) {
      assertNotNull( bad.replace( "\u0000", "\\0" ), LinkTargets.reason( bad ) );
      assertFalse( bad.replace( "\u0000", "\\0" ), LinkTargets.allowedInOutput( bad ) );
    }
  }

  /** OPENINMANTLETAB's link, exactly as it writes it, with a safe url; nothing else in a javascript: link. */
  @Test
  public void theMantleTabLinkIsAllowedOnlyAsOpenInMantleTabWritesIt() {
    String safe = mantleTab( "Sales 'Q1'", "/pentaho/api/repos/:public:Sales.prpt/viewer?region=EMEA&x=\\y" );
    assertTrue( safe, LinkTargets.allowedInOutput( safe ) );
    assertTrue( LinkTargets.allowedInOutput( mantleTab( "Docs", "https://example.com/" ) ) );

    for ( String bad : new String[] {
      mantleTab( "x", "javascript:alert(1)" ),
      mantleTab( "x", " JAVA\tscript:alert(1)" ),
      mantleTab( "x", "data:text/html,<script>alert(1)</script>" ),
      "javascript:top.mantle_openTab('x','x','/ok');alert(1)",
      "javascript:top.mantle_openTab('x','x','/ok')//",
      "javascript:top.mantle_openTab('x'+alert(1)+'','x','/ok')",
      "javascript:top.mantle_openTab('x','x','/ok'+alert(1))",
      "javascript:top.mantle_openTab('x','x',alert(1))",
      "javascript:top.mantle_openTab('x','x','/ok\\')",
      "javascript:mantle_openTab('x','x','/ok')",
      "javascript:alert(1)//top.mantle_openTab('x','x','/ok')" } ) {
      assertFalse( bad, LinkTargets.allowedInOutput( bad ) );
    }
  }

  private static String mantleTab( String text, String url ) {
    return "javascript:top.mantle_openTab('" + QuoteTextFunction.saveConvert( text ) + "','"
      + QuoteTextFunction.saveConvert( text ) + "','" + QuoteTextFunction.saveConvert( url ) + "')";
  }

  @Test
  public void theWriterLeavesOutRefusedLinksAndKeepsTheRest() throws Exception {
    StringWriter out = new StringWriter();
    LinkFilteringXmlWriter w = new LinkFilteringXmlWriter( out, new org.pentaho.reporting.libraries.xmlns.writer.DefaultTagDescription() );
    w.addImpliedNamespace( XHTML, "" );
    AttributeList a = new AttributeList();
    a.setAttribute( XHTML, "href", "javascript:alert(1)" );
    a.setAttribute( XHTML, "title", "Total" );
    w.writeTag( XHTML, "a", a, false );
    w.writeText( "Sales" );
    w.writeCloseTag();
    w.writeTag( XHTML, "img", "src", "data:text/html,x", true );
    w.writeTag( XHTML, "form", "action", "vbscript:x", true );
    AttributeList img = new AttributeList();
    img.setAttribute( XHTML, "src", "picture12.png" );
    img.setAttribute( XHTML, "srcset", "a.png 1x, javascript:alert(1) 2x" );
    w.writeTag( XHTML, "img", img, true );
    w.writeTag( XHTML, "a", "href", "https://example.com/", false );
    w.writeCloseTag();
    w.close();
    String html = out.toString().toLowerCase( Locale.ROOT );
    assertFalse( html, html.contains( "javascript" ) || html.contains( "data:" ) || html.contains( "vbscript" ) );
    assertTrue( html, html.contains( "title=\"total\"" ) && html.contains( "sales" ) );
    assertTrue( html, html.contains( "src=\"picture12.png\"" ) );
    assertTrue( html, html.contains( "href=\"https://example.com/\"" ) );

    AttributeList clean = new AttributeList();
    clean.setAttribute( XHTML, "href", "/pentaho/Home" );
    assertSame( clean, LinkFilteringXmlWriter.filter( "a", clean ) );
  }

  /** The whole HTML export: links from the report, a field-like value, and rich text. */
  @Test
  public void theHtmlExportWritesScriptLinksAsPlainText() throws Exception {
    MasterReport report = new MasterReport();
    report.getReportHeader().addElement( link( 0, "Click me", "javascript:alert(document.cookie)" ) );
    report.getReportHeader().addElement( link( 1, "Encoded", " &#106;ava\tscript:alert(1)" ) );
    report.getReportHeader().addElement( link( 2, "Data", "data:text/html,<script>alert(1)</script>" ) );
    report.getReportHeader().addElement( link( 3, "Safe", "https://example.com/report?id=7" ) );
    report.getReportHeader().addElement( link( 4, "Tab", mantleTab( "Sales", "/pentaho/api/repos/:public:x.prpt/viewer" ) ) );

    LabelElementFactory rich = new LabelElementFactory();
    rich.setText( "<a href=\"javascript:alert('rich')\">rich link</a> <a href=\"https://example.com/rich\">ok link</a>" );
    rich.setMinimumWidth( 400f );
    rich.setMinimumHeight( 20f );
    rich.setY( 5 * 25f );
    Element r = rich.createElement();
    r.setAttribute( AttributeNames.Core.NAMESPACE, AttributeNames.Core.RICH_TEXT_TYPE, "text/html" );
    report.getReportHeader().addElement( r );

    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    HtmlReportUtil.createStreamHTML( report, bytes );
    String html = bytes.toString( "UTF-8" );
    String lower = html.toLowerCase( Locale.ROOT );
    assertFalse( "no script link survives", lower.contains( "javascript:alert" ) || lower.contains( "data:text/html" )
      || lower.contains( "&amp;#106;ava" ) );
    for ( String text : new String[] { "Click me", "Encoded", "Data", "Safe", "Tab", "rich link", "ok link" } ) {
      assertTrue( text + " is still shown", html.contains( text ) );
    }
    assertTrue( html, html.contains( "href=\"https://example.com/report?id=7\"" ) );
    assertTrue( html, html.contains( "https://example.com/rich" ) );
    assertTrue( "OPENINMANTLETAB still opens a tab", html.contains( "javascript:top.mantle_openTab(" ) );
    assertEquals( 1, html.split( "mantle_openTab", -1 ).length - 1 );
  }

  /** One per row: overlapping elements are not all written by the table export. */
  private static Element link( int row, String text, String target ) {
    LabelElementFactory f = new LabelElementFactory();
    f.setText( text );
    f.setY( row * 25f );
    f.setMinimumWidth( 200f );
    f.setMinimumHeight( 20f );
    Element e = f.createElement();
    e.getStyle().setStyleProperty( ElementStyleKeys.HREF_TARGET, target );
    return e;
  }
}

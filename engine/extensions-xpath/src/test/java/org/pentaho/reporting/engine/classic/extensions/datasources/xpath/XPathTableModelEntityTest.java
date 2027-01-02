/*
 * SPDX-License-Identifier: LGPL-2.1-only
 * Copyright (C) 2026 CrossWalk Data and contributors
 */

package org.pentaho.reporting.engine.classic.extensions.datasources.xpath;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.ReportDataFactoryException;
import org.pentaho.reporting.engine.classic.core.StaticDataRow;
import org.pentaho.reporting.libraries.resourceloader.ResourceData;
import org.pentaho.reporting.libraries.resourceloader.ResourceManager;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The XPath queries' parser reads no document type declarations and no external entities. */
public class XPathTableModelEntityTest {
  private static final String SECRET = "XPATH-ENTITY-SECRET";
  private File secret;
  private File xml;

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  @Before
  public void files() throws Exception {
    secret = File.createTempFile( "xpath-secret", ".txt" );
    Files.write( secret.toPath(), SECRET.getBytes( StandardCharsets.UTF_8 ) );
    xml = File.createTempFile( "xpath-entity", ".xml" );
    Files.write( xml.toPath(), ( "<?xml version=\"1.0\"?><!DOCTYPE result-set [<!ENTITY x SYSTEM \"" + secret.toURI() + "\">]>"
      + "<result-set><row><NAME>&x;</NAME></row></result-set>" ).getBytes( StandardCharsets.UTF_8 ) );
  }

  @After
  public void clean() {
    secret.delete();
    xml.delete();
    ClassicEngineBoot.getInstance().getEditableConfig().setConfigProperty( LegacyXPathTableModel.XPATH_ENABLE_DTDS, null );
  }

  private String run() throws Exception {
    ResourceManager rm = new ResourceManager();
    ResourceData data = rm.load( rm.createKey( xml ) );
    try {
      XPathTableModel m = new XPathTableModel( data, rm, "/result-set/row", new StaticDataRow(), -1 );
      StringBuilder all = new StringBuilder();
      for ( int r = 0; r < m.getRowCount(); r++ ) {
        for ( int c = 0; c < m.getColumnCount(); c++ ) {
          all.append( m.getValueAt( r, c ) ).append( '|' );
        }
      }
      return all.toString();
    } catch ( ReportDataFactoryException refused ) {
      return "refused";
    }
  }

  @Test
  public void aDocumentTypeIsRefused() throws Exception {
    String values = run();
    Assert.assertFalse( values, values.contains( SECRET ) );
    Assert.assertEquals( "refused", values );
  }

  @Test
  public void withDocumentTypesAllowedExternalEntitiesStillAreNotRead() throws Exception {
    ClassicEngineBoot.getInstance().getEditableConfig().setConfigProperty( LegacyXPathTableModel.XPATH_ENABLE_DTDS, "true" );
    String values = run();
    Assert.assertFalse( values, values.contains( SECRET ) );
  }
}

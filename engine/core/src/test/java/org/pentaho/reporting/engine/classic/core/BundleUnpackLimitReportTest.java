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

package org.pentaho.reporting.engine.classic.core;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.pentaho.reporting.libraries.docbundle.bundleloader.BundleUnpackLimit;
import org.pentaho.reporting.libraries.resourceloader.ResourceException;
import org.pentaho.reporting.libraries.resourceloader.ResourceManager;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.Assert.*;

/**
 * Helix CWBA-546: reports opened the way the server opens a stored report are checked for what they unpack to first.
 * Real reports, including this engine's largest test report (0.85 MB unpacked), are far below the defaults.
 */
public class BundleUnpackLimitReportTest {
  private static final File REPORTS = new File( "src/test/resources/test-gold/reports" );

  @Before
  public void setUp() {
    ClassicEngineBoot.getInstance().start();
  }

  @After
  public void clear() {
    System.clearProperty( BundleUnpackLimit.ENTRIES );
  }

  @Test
  public void theTestReportsOpenWithTheDefaults() throws Exception {
    List<Path> all;
    try ( Stream<Path> s = Files.list( REPORTS.toPath() ) ) {
      all = s.filter( p -> p.toString().endsWith( ".prpt" ) ).collect( Collectors.toList() );
    }
    assertTrue( "the reports are there: " + all.size(), all.size() > 20 );
    for ( Path p : all ) {
      ResourceManager manager = new ResourceManager();
      manager.registerDefaults();
      assertNotNull( p.toString(), manager.createDirectly( p.toFile(), MasterReport.class ).getResource() );
    }
  }

  @Test
  public void aReportOverTheLimitDoesNotOpen() throws Exception {
    File largest = new File( REPORTS, "Prd-2087.prpt" );
    System.setProperty( BundleUnpackLimit.ENTRIES, "5" );
    ResourceManager manager = new ResourceManager();
    manager.registerDefaults();
    try {
      manager.createDirectly( largest, MasterReport.class );
      fail( "over the limit" );
    } catch ( ResourceException e ) {
      String messages = "";
      for ( Throwable t = e; t != null; t = t.getCause() ) {
        messages += t.getMessage() + "\n";
      }
      assertTrue( messages, messages.contains( "The report holds more than 5 files, the most a report may hold" ) );
    }
  }
}

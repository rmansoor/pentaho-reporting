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

package org.pentaho.reporting.engine.classic.extensions.datasources.kettle;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.pentaho.di.core.KettleEnvironment;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.reporting.engine.classic.core.ReportDataFactoryException;
import org.pentaho.reporting.libraries.resourceloader.ResourceKey;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class KettleRunPolicyTest {

  /** Stands in for the server's PdiReportSources. */
  public static final class FakeServer {
    static final List<String[]> CALLS = new ArrayList<>();
    static String answer;

    public static String refusal( String schema, String identifier, String transformation, String sha256 ) {
      CALLS.add( new String[] { schema, identifier, transformation, sha256 } );
      return answer;
    }
  }

  /** A server whose check fails. */
  public static final class BrokenServer {
    public static String refusal( String schema, String identifier, String transformation, String sha256 ) {
      throw new IllegalStateException( "down" );
    }
  }

  private TransMeta trans;

  @Before
  public void setUp() throws Exception {
    KettleEnvironment.init( false );
    KettleRunPolicy.reset();
    FakeServer.CALLS.clear();
    FakeServer.answer = null;
    trans = new TransMeta();
    trans.setName( "Regional cleanup" );
  }

  @After
  public void tearDown() {
    KettleRunPolicy.reset();
  }

  private static Method server( Class<?> c ) {
    return KettleRunPolicy.platform( c.getName(), KettleRunPolicyTest.class.getClassLoader() );
  }

  @Test
  public void theServerIsAskedWithTheReportFileAndTheTransformationsHash() throws Exception {
    ResourceKey file = new ResourceKey( "pentaho2", "/public/sales.prpt", null );
    ResourceKey entry = new ResourceKey( file, "zip", "content.xml", null );
    KettleRunPolicy.check( server( FakeServer.class ), entry, trans );
    assertEquals( 1, FakeServer.CALLS.size() );
    String[] call = FakeServer.CALLS.get( 0 );
    assertEquals( "pentaho2", call[ 0 ] );
    assertEquals( "/public/sales.prpt", call[ 1 ] );
    assertEquals( "Regional cleanup", call[ 2 ] );
    assertEquals( KettleRunPolicy.sha256( trans ), call[ 3 ] );
    assertTrue( call[ 3 ].matches( "[0-9a-f]{64}" ) );
  }

  @Test
  public void aRefusalStopsTheTransformationAndSaysWhy() {
    FakeServer.answer = "the report can be changed by user suzy";
    try {
      KettleRunPolicy.check( server( FakeServer.class ), new ResourceKey( "pentaho2", "/x.prpt", null ), trans );
      fail( "expected a refusal" );
    } catch ( ReportDataFactoryException e ) {
      assertTrue( e.getMessage(), e.getMessage().contains( "user suzy" ) );
      assertTrue( e.getMessage(), e.getMessage().contains( "Regional cleanup" ) );
      // its own type, which the platform's reporting action shows as the run's failure reason
      assertTrue( e instanceof KettleRunRefusedException );
    }
  }

  @Test
  public void aFailingServerCheckRefuses() {
    try {
      KettleRunPolicy.check( server( BrokenServer.class ), new ResourceKey( "pentaho2", "/x.prpt", null ), trans );
      fail( "expected a refusal" );
    } catch ( ReportDataFactoryException e ) {
      assertNotNull( e.getMessage() );
      assertTrue( "a failed check is not a refusal for people", !( e instanceof KettleRunRefusedException ) );
    }
  }

  @Test
  public void noServerMeansNoCheck() {
    assertNull( KettleRunPolicy.platform( "org.example.NoSuchServer", getClass().getClassLoader() ) );
    // remembered: not looked up again
    assertNull( KettleRunPolicy.platform( FakeServer.class.getName(), getClass().getClassLoader() ) );
  }

  @Test
  public void aReportWithoutAKeyIsStillChecked() throws Exception {
    KettleRunPolicy.check( server( FakeServer.class ), null, trans );
    assertNull( FakeServer.CALLS.get( 0 )[ 0 ] );
    assertNull( FakeServer.CALLS.get( 0 )[ 1 ] );
  }

  @Test
  public void aChangedTransformationHasAnotherHash() throws Exception {
    String before = KettleRunPolicy.sha256( trans );
    trans.setDescription( "changed" );
    assertTrue( !before.equals( KettleRunPolicy.sha256( trans ) ) );
  }
}

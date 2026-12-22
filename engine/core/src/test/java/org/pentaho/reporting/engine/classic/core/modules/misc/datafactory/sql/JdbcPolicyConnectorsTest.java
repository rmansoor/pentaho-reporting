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

package org.pentaho.reporting.engine.classic.core.modules.misc.datafactory.sql;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;

import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** CWBA-625: the URLs of the server's installed connectors, by their prefixes. */
public class JdbcPolicyConnectorsTest {

  private static final JdbcPolicy.ConnectorUrl FOO =
    new JdbcPolicy.ConnectorUrl( "foo", List.of( "jdbc:foo:" ), "com.example.foo.Driver" );
  private static final JdbcPolicy.ConnectorUrl FOOBAR =
    new JdbcPolicy.ConnectorUrl( "foobar", List.of( "jdbc:foobar:" ), "com.example.foobar.Driver" );
  private static final JdbcPolicy.ConnectorUrl POSTGRES_CLOUD =
    new JdbcPolicy.ConnectorUrl( "pg-cloud", List.of( "jdbc:postgresql://cloud.example.com" + ":" ), "org.postgresql.Driver" );

  private final JdbcPolicy p = new JdbcPolicy( JdbcPolicy.Mode.ALLOW_LIST, JdbcPolicy.DEFAULT_SCHEMES, List.of( FOO ) );

  @Before
  public void policyOn() {
    ClassicEngineBoot.getInstance().start();
    ClassicEngineBoot.getInstance().getEditableConfig().setConfigProperty( JdbcPolicies.MODE, "ALLOW_LIST" );
  }

  @After
  public void policyAsConfigured() {
    ClassicEngineBoot.getInstance().getEditableConfig().setConfigProperty( JdbcPolicies.MODE, "OFF" );
    JdbcPolicies.resetConnectors();
  }

  private static String why( JdbcPolicy policy, String driver, String url ) {
    return policy.reason( driver, url, Collections.<String, String>emptyMap() );
  }

  @Test
  public void anInstalledConnectorsUrlIsAllowedOffTheAllowList() {
    assertNull( why( p, null, "jdbc:foo://db.example.com/sales" ) );
    assertNull( why( p, "com.example.foo.Driver", "JDBC:FOO://db/sales" ) );
  }

  @Test
  public void theUrlOfAConnectorThatIsNotInstalledIsRefused() {
    String r = why( p, null, "jdbc:clickhouse://db/x" );
    assertNotNull( r );
    assertTrue( r, r.startsWith( "jdbc:clickhouse connections aren't allowed on this server" ) );
    assertTrue( r, r.endsWith( "; installed connectors: jdbc:foo:" ) );
    // no connector: exactly the old message
    assertEquals( "jdbc:clickhouse connections aren't allowed on this server; allowed: db2, h2, hsqldb, mariadb, mysql, "
      + "oracle, postgresql, redshift, snowflake, sqlserver, vertica", why( JdbcPolicy.defaults(), null, "jdbc:clickhouse://db/x" ) );
  }

  @Test
  public void aPrefixMatchesOnlyUpToItsSeparator() {
    // jdbc:foo: never matches jdbc:foobar:
    assertNotNull( why( p, null, "jdbc:foobar://db/x" ) );
    assertNull( p.connectorFor( "jdbc:foobar://db/x" ) );
    // a prefix without its separator is ignored altogether
    JdbcPolicy.ConnectorUrl loose = new JdbcPolicy.ConnectorUrl( "loose", List.of( "jdbc:foo", "jdbc:", "foo:" ), "x.Driver" );
    assertTrue( loose.prefixes().isEmpty() );
    // with both installed, the longest prefix wins
    JdbcPolicy both = new JdbcPolicy( JdbcPolicy.Mode.ALLOW_LIST, JdbcPolicy.DEFAULT_SCHEMES, List.of( FOO, FOOBAR ) );
    assertSame( FOOBAR, both.connectorFor( "jdbc:foobar://db/x" ) );
    assertSame( FOO, both.connectorFor( "jdbc:foo://db/x" ) );
    JdbcPolicy pg = new JdbcPolicy( JdbcPolicy.Mode.ALLOW_LIST, JdbcPolicy.DEFAULT_SCHEMES, List.of( POSTGRES_CLOUD ) );
    assertSame( POSTGRES_CLOUD, pg.connectorFor( "jdbc:postgresql://cloud.example.com:5432/x" ) );
    assertNull( pg.connectorFor( "jdbc:postgresql://db/x" ) );
  }

  @Test
  public void aConnectionMayNameOnlyItsConnectorsDriver() {
    assertEquals( "The driver class com.example.Other isn't the driver of the connector foo",
      why( p, "com.example.Other", "jdbc:foo://db/x" ) );
    // a built-in scheme a connector also answers: the connector's driver, not another known one
    JdbcPolicy pg = new JdbcPolicy( JdbcPolicy.Mode.ALLOW_LIST, JdbcPolicy.DEFAULT_SCHEMES, List.of(
      new JdbcPolicy.ConnectorUrl( "pg", List.of( "jdbc:postgresql:" ), "org.postgresql.Driver" ) ) );
    assertNull( why( pg, "org.postgresql.Driver", "jdbc:postgresql://db/x" ) );
    assertNotNull( why( pg, "com.mysql.cj.jdbc.Driver", "jdbc:postgresql://db/x" ) );
  }

  @Test
  public void theOtherRulesStillApplyToConnectorUrls() {
    assertTrue( why( p, null, "jdbc:foo://db/x?socketFactory=x.Y" ).contains( "isn't allowed for jdbc:foo" ) );
    assertTrue( p.reason( null, "jdbc:foo://db/x", Map.of( "SQL_CONNECT", "DROP TABLE x" ) ).contains( "SQL_CONNECT" ) );
    JdbcPolicy h2 = new JdbcPolicy( JdbcPolicy.Mode.ALLOW_LIST, Collections.<String>emptySet(), List.of(
      new JdbcPolicy.ConnectorUrl( "h2", List.of( "jdbc:h2:" ), "org.h2.Driver" ) ) );
    assertTrue( why( h2, null, "jdbc:h2:mem:x;INIT=RUNSCRIPT FROM 'x'" ).contains( "INIT" ) );
    assertTrue( why( h2, null, "jdbc:h2:mem:x" ).startsWith( "Embedded H2 databases" ) );
    assertTrue( why( h2, null, "jdbc:h2:~/x" ).startsWith( "jdbc:h2 connections must be" ) );
    assertNull( why( h2, null, "jdbc:h2:tcp://db/x" ) );
    JdbcPolicy jndiOnly = new JdbcPolicy( JdbcPolicy.Mode.JNDI_ONLY, null, List.of( FOO ) );
    assertNotNull( why( jndiOnly, null, "jdbc:foo://db/x" ) );
  }

  @Test
  public void theEngineAsksTheServerForItsConnectors() throws Exception {
    // outside the server there is no platform: no connectors, the old policy
    assertTrue( JdbcPolicies.platformConnectors().isEmpty() );
    assertTrue( JdbcPolicies.current().connectors().isEmpty() );

    JdbcPolicies.setConnectors( () -> List.of( FOO ) );
    assertEquals( List.of( FOO ), JdbcPolicies.current().connectors() );
    DriverConnectionProvider refused = new DriverConnectionProvider();
    refused.setUrl( "jdbc:foobar://db/x" );
    try {
      refused.createConnection( null, null );
      fail();
    } catch ( SQLException e ) {
      assertTrue( e.getMessage(), e.getMessage().contains( "isn't allowed on this server" ) );
    }
    // an installed connector's URL gets past the policy to the driver (none here)
    DriverConnectionProvider allowed = new DriverConnectionProvider();
    allowed.setUrl( "jdbc:foo://127.0.0.1:1/x" );
    try {
      allowed.createConnection( null, null );
      fail();
    } catch ( SQLException e ) {
      assertTrue( e.getMessage(), !e.getMessage().contains( "isn't allowed on this server" ) );
    }

    // a failing source counts as no connectors
    JdbcPolicies.setConnectors( () -> {
      throw new IllegalStateException( "boom" );
    } );
    assertTrue( JdbcPolicies.current().connectors().isEmpty() );
  }
}

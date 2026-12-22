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

import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.libraries.base.config.Configuration;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The configured {@link JdbcPolicy} (CWBA-298), from the engine's configuration:
 * <ul>
 *   <li>{@value #MODE}: ALLOW_LIST (the default), JNDI_ONLY, or OFF (no checks: for Report Designer on a desktop);</li>
 *   <li>{@value #SCHEMES}: the allowed JDBC schemes, comma-separated (default: every scheme the policy knows);</li>
 *   <li>{@value #TRUST_EMBEDDED}: true lets embedded H2 and HSQLDB in-memory databases open (default false: their user
 *   is the database's administrator, who can read server files).</li>
 * </ul>
 */
public final class JdbcPolicies {
  public static final String PREFIX = "org.pentaho.reporting.engine.classic.core.modules.misc.datafactory.sql.JdbcPolicy";
  public static final String MODE = PREFIX + ".Mode";
  public static final String SCHEMES = PREFIX + ".Schemes";
  public static final String TRUST_EMBEDDED = PREFIX + ".TrustEmbeddedDatabases";

  private JdbcPolicies() {
  }

  /**
   * Where the installed connectors come from (CWBA-625). In the Helix server they are the platform's loaded
   * connectors ({@code org.pentaho.platform.plugin.services.connectors.Connectors.urlRules()}, found by name so the
   * engine needs no platform library); elsewhere (Report Designer) there are none.
   */
  private static volatile Supplier<List<JdbcPolicy.ConnectorUrl>> connectors = JdbcPolicies::platformConnectors;

  /** Sets where the installed connectors come from; null for none. For the server's start-up and for tests. */
  public static void setConnectors( Supplier<List<JdbcPolicy.ConnectorUrl>> source ) {
    connectors = source == null ? List::of : source;
  }

  /** Back to the platform's connectors. */
  public static void resetConnectors() {
    connectors = JdbcPolicies::platformConnectors;
  }

  /** The policy, or null when checks are off. */
  public static JdbcPolicy current() {
    JdbcPolicy p = from( ClassicEngineBoot.getInstance().getGlobalConfig() );
    if ( p == null ) {
      return null;
    }
    List<JdbcPolicy.ConnectorUrl> installed;
    try {
      installed = connectors.get();
    } catch ( RuntimeException e ) {
      installed = List.of();
    }
    return installed == null || installed.isEmpty() ? p : new JdbcPolicy( p.mode(), p.schemes(), installed );
  }

  private static final String PLATFORM_CONNECTORS = "org.pentaho.platform.plugin.services.connectors.Connectors";
  private static volatile Method urlRules;
  private static volatile boolean noPlatform;

  /**
   * The platform's loaded connectors: {@code Connectors.urlRules()} returns, for each, a map with "id", "prefixes"
   * (a list of strings) and "driverClass". None when the platform isn't there.
   */
  static List<JdbcPolicy.ConnectorUrl> platformConnectors() {
    return platformConnectors( PLATFORM_CONNECTORS, JdbcPolicies.class.getClassLoader() );
  }

  /** {@link #platformConnectors()} with the class and loader given; remembers when there is no platform. */
  static List<JdbcPolicy.ConnectorUrl> platformConnectors( String className, ClassLoader loader ) {
    if ( noPlatform ) {
      return List.of();
    }
    try {
      Method m = urlRules;
      if ( m == null ) {
        m = urlRules( className, loader );
        urlRules = m;
      }
      return connectors( m );
    } catch ( ClassNotFoundException | NoSuchMethodException | LinkageError e ) {
      // LinkageError: the platform's class is there but not what it needs (CWBA-625: Connectors without the
      // connector runtime throws NoClassDefFoundError on lookup); the same as no platform
      noPlatform = true;
      return List.of();
    } catch ( ReflectiveOperationException | RuntimeException e ) {
      return List.of();
    }
  }

  /** The {@code urlRules()} method of the named class, as the given class loader finds it. */
  static Method urlRules( String className, ClassLoader loader ) throws ClassNotFoundException, NoSuchMethodException {
    return Class.forName( className, true, loader ).getMethod( "urlRules" );
  }

  /** The connectors one {@code urlRules()} call lists. */
  @SuppressWarnings( "unchecked" )
  static List<JdbcPolicy.ConnectorUrl> connectors( Method urlRules ) throws ReflectiveOperationException {
    List<JdbcPolicy.ConnectorUrl> out = new ArrayList<>();
    for ( Map<String, Object> rule : (List<Map<String, Object>>) urlRules.invoke( null ) ) {
      Object prefixes = rule.get( "prefixes" );
      out.add( new JdbcPolicy.ConnectorUrl( String.valueOf( rule.get( "id" ) ),
        prefixes instanceof List ? (List<String>) prefixes : List.of(), (String) rule.get( "driverClass" ) ) );
    }
    return out;
  }

  /** For tests: forget what the platform lookup found, so the next call looks again. */
  static void forgetPlatform() {
    urlRules = null;
    noPlatform = false;
  }

  static JdbcPolicy from( Configuration config ) {
    String mode = config == null ? null : config.getConfigProperty( MODE );
    if ( "OFF".equalsIgnoreCase( mode == null ? "" : mode.trim() ) ) {
      return null;
    }
    Set<String> schemes = null;
    String list = config == null ? null : config.getConfigProperty( SCHEMES );
    if ( list != null && !list.isBlank() ) {
      schemes = new LinkedHashSet<>();
      for ( String s : list.split( "," ) ) {
        String sc = s.trim().toLowerCase( java.util.Locale.ROOT );
        if ( JdbcPolicy.DRIVERS.containsKey( sc ) ) {
          schemes.add( sc );
        }
      }
    }
    return new JdbcPolicy( "JNDI_ONLY".equalsIgnoreCase( mode == null ? "" : mode.trim() ) ? JdbcPolicy.Mode.JNDI_ONLY : JdbcPolicy.Mode.ALLOW_LIST, schemes );
  }

  /** Whether embedded H2 / HSQLDB in-memory databases may open. */
  public static boolean trustEmbedded() {
    Configuration c = ClassicEngineBoot.getInstance().getGlobalConfig();
    return c != null && "true".equalsIgnoreCase( c.getConfigProperty( TRUST_EMBEDDED, "false" ) );
  }
}

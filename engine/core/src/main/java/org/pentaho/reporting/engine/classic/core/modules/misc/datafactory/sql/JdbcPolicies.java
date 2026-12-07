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

import java.util.LinkedHashSet;
import java.util.Set;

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

  /** The policy, or null when checks are off. */
  public static JdbcPolicy current() {
    return from( ClassicEngineBoot.getInstance().getGlobalConfig() );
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

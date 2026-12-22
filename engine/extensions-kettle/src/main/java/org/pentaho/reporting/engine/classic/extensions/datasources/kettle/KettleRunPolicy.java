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

import org.pentaho.di.trans.TransMeta;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.DataFactoryContext;
import org.pentaho.reporting.engine.classic.core.ReportDataFactoryException;
import org.pentaho.reporting.libraries.base.config.Configuration;
import org.pentaho.reporting.libraries.resourceloader.ResourceKey;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Asks the Pentaho Server whether a report may run the transformation of one of its PDI data sources, before the
 * transformation starts. A transformation runs with the rights of the process that runs the report; on a server
 * that is the server itself, so the server decides (its {@code PdiReportSources}, found by name so the engine needs
 * no platform library). Where there is no server (Report Designer, PDI's report output) nothing is asked.
 * <p>
 * {@value #MODE}: PLATFORM (the default: ask the server when there is one) or OFF.
 */
public final class KettleRunPolicy {
  public static final String MODE =
    "org.pentaho.reporting.engine.classic.extensions.datasources.kettle.RunPolicy.Mode";
  static final String PLATFORM_CLASS = "org.pentaho.platform.plugin.services.reporting.PdiReportSources";

  private static volatile Method refusal;
  private static volatile boolean noPlatform;

  private KettleRunPolicy() {
  }

  /**
   * Throws when the transformation may not run for this report.
   */
  static void check( final DataFactoryContext context, final TransMeta transMeta ) throws ReportDataFactoryException {
    final Configuration config = ClassicEngineBoot.getInstance().getGlobalConfig();
    if ( "OFF".equalsIgnoreCase( config.getConfigProperty( MODE, "PLATFORM" ) ) ) {
      return;
    }
    final Method m;
    try {
      m = platform( PLATFORM_CLASS, KettleRunPolicy.class.getClassLoader() );
    } catch ( final IllegalStateException e ) {
      throw new ReportDataFactoryException( "The server could not check the transformation of this data source", e );
    }
    if ( m == null ) {
      return;
    }
    check( m, context == null ? null : context.getContextKey(), transMeta );
  }

  /** {@link #check(DataFactoryContext, TransMeta)} with the server's method given. */
  static void check( final Method m, final ResourceKey contextKey, final TransMeta transMeta )
    throws ReportDataFactoryException {
    final ResourceKey root = root( contextKey );
    final String schema = root == null || root.getSchema() == null ? null : String.valueOf( root.getSchema() );
    final String identifier = root == null ? null : root.getIdentifierAsString();
    final String name = transMeta == null ? null : transMeta.getName();
    final Object why;
    try {
      why = m.invoke( null, schema, identifier, name, sha256( transMeta ) );
    } catch ( final InvocationTargetException | IllegalAccessException | RuntimeException e ) {
      throw new ReportDataFactoryException( "The server could not check the transformation of this data source", e );
    }
    if ( why != null ) {
      throw new ReportDataFactoryException( "The transformation" + ( name == null ? "" : " '" + name + "'" )
        + " of this data source may not run on this server: " + why );
    }
  }

  /** The SHA-256 (hex) of the transformation's XML, as it will run. */
  static String sha256( final TransMeta transMeta ) throws ReportDataFactoryException {
    try {
      final String xml = transMeta == null ? "" : transMeta.getXML();
      final byte[] digest = MessageDigest.getInstance( "SHA-256" ).digest( xml.getBytes( StandardCharsets.UTF_8 ) );
      final StringBuilder b = new StringBuilder( 64 );
      for ( final byte x : digest ) {
        b.append( Character.forDigit( ( x >> 4 ) & 0xF, 16 ) ).append( Character.forDigit( x & 0xF, 16 ) );
      }
      return b.toString();
    } catch ( final Exception e ) {
      throw new ReportDataFactoryException( "The transformation of this data source could not be read", e );
    }
  }

  /** The outermost key: for a report in the server's repository, the report file itself. */
  static ResourceKey root( final ResourceKey key ) {
    ResourceKey k = key;
    while ( k != null && k.getParent() != null ) {
      k = k.getParent();
    }
    return k;
  }

  /** The server's check, or null where there is no server. */
  static Method platform( final String className, final ClassLoader loader ) {
    if ( noPlatform ) {
      return null;
    }
    Method m = refusal;
    if ( m != null ) {
      return m;
    }
    try {
      m = Class.forName( className, true, loader )
        .getMethod( "refusal", String.class, String.class, String.class, String.class );
      refusal = m;
      return m;
    } catch ( final ClassNotFoundException | NoSuchMethodException e ) {
      noPlatform = true;
      return null;
    } catch ( final LinkageError e ) {
      // the class is there but can't load: that is a server, so refuse rather than run unchecked
      throw new IllegalStateException( "The server's transformation check could not load", e );
    }
  }

  /** For tests. */
  static void reset() {
    refusal = null;
    noPlatform = false;
  }
}

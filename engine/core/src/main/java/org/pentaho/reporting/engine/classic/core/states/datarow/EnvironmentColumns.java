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



package org.pentaho.reporting.engine.classic.core.states.datarow;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.pentaho.reporting.engine.classic.core.ReportEnvironmentDataRow;
import org.pentaho.reporting.engine.classic.core.function.ProcessingContext;
import org.pentaho.reporting.libraries.resourceloader.ResourceKey;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The names the report environment fills (env::username, env::roles, ..). Reports filter data by these values, so a
 * parameter, an imported parameter, a function or a query column of the same name never replaces them: the
 * environment's value is kept, and the log says once per report run and name that the report tried.
 * <p/>
 * One instance is shared by all data-rows of a report run, those of its sub-reports included.
 */
final class EnvironmentColumns {
  private static final Log logger = LogFactory.getLog( GlobalMasterRow.class );
  private static final Consumer<String> LOG = logger::warn;
  /** Where the warnings go: the log, or a test's list. */
  private static volatile Consumer<String> warnings = LOG;

  static void setWarnings( final Consumer<String> sink ) {
    warnings = sink == null ? LOG : sink;
  }

  private final Set<String> names;
  private final Set<String> reported;
  private final String report;

  EnvironmentColumns( final ReportEnvironmentDataRow environment, final ProcessingContext context ) {
    this.names = new HashSet<String>( Arrays.asList( environment.getColumnNames() ) );
    this.reported = new HashSet<String>();
    this.report = describe( context.getContentBase() );
  }

  boolean contains( final String name ) {
    return names.contains( name );
  }

  /**
   * Logs that a value wasn't used. Sub-reports that import everything pass the environment's own value on, which is
   * no attempt to replace it.
   */
  void ignored( final String name, final Object environmentValue, final Object value ) {
    if ( Objects.deepEquals( environmentValue, value ) == false && reported.add( name ) ) {
      warnings.accept( "Report " + report + ": the report has a parameter, function or query column named " + name
          + ", which is the name of a system value. The report's own value is not used." );
    }
  }

  private static String describe( final ResourceKey contentBase ) {
    ResourceKey key = contentBase;
    String text = null;
    while ( key != null ) {
      // the outermost key is the report file, the inner ones are entries in it
      final String s = key.getIdentifierAsString();
      text = s == null ? text : s;
      key = key.getParent();
    }
    return text == null ? "(unnamed)" : "'" + text.replaceAll( "\\p{Cntrl}", " " ) + "'";
  }
}

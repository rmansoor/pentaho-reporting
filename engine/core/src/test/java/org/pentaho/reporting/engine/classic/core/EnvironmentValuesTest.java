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

import org.apache.commons.logging.LogFactory;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.elementfactory.TextFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.function.FormulaExpression;
import org.pentaho.reporting.engine.classic.core.metadata.DataFactoryMetaData;
import org.pentaho.reporting.engine.classic.core.metadata.DataFactoryRegistry;
import org.pentaho.reporting.engine.classic.core.modules.misc.datafactory.sql.ConnectionProvider;
import org.pentaho.reporting.engine.classic.core.modules.misc.datafactory.sql.SQLReportDataFactory;
import org.pentaho.reporting.engine.classic.core.modules.output.table.csv.CSVReportUtil;
import org.pentaho.reporting.engine.classic.core.modules.output.table.html.HtmlReportUtil;
import org.pentaho.reporting.engine.classic.core.parameters.DefaultListParameter;
import org.pentaho.reporting.engine.classic.core.parameters.DefaultParameterContext;
import org.pentaho.reporting.engine.classic.core.parameters.DefaultParameterDefinition;
import org.pentaho.reporting.engine.classic.core.parameters.ParameterAttributeNames;
import org.pentaho.reporting.engine.classic.core.parameters.ParameterContext;
import org.pentaho.reporting.engine.classic.core.parameters.PlainParameter;
import org.pentaho.reporting.engine.classic.core.util.ReportParameterValues;
import org.pentaho.reporting.engine.classic.core.states.datarow.GlobalMasterRow;
import org.pentaho.reporting.libraries.resourceloader.ResourceKey;

import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;
import java.awt.geom.Point2D;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The values the report environment answers (env::username, env::roles, ..) are the environment's: nothing inside a
 * report can replace them, in the master report and in sub-reports of any depth.
 */
public class EnvironmentValuesTest {
  private static final String USER = "env::username";
  private static final String ROLES = "env::roles";
  private static final String ROLES_ARRAY = "env::roles-array";

  /** Every value a query was run with, as "query name=value". */
  private final Set<String> seen = new LinkedHashSet<String>();

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  /** Records the parameters it is queried with. */
  public static class Recorder extends TableDataFactory {
    private final Set<String> seen;

    Recorder( final Set<String> seen, final String query, final String column, final Object value ) {
      super( query, new DefaultTableModel( new Object[][] { { value } }, new String[] { column } ) );
      this.seen = seen;
    }

    @Override
    public DataFactoryMetaData getMetaData() {
      return DataFactoryRegistry.getInstance().getMetaData( TableDataFactory.class.getName() );
    }

    @Override
    public TableModel queryData( final String query, final DataRow parameters ) throws ReportDataFactoryException {
      for ( final String name : new String[] { USER, ROLES, ROLES_ARRAY, "WHO" } ) {
        final Object o = parameters.get( name );
        seen.add( query + " " + name + "=" + ( o instanceof Object[] ? Arrays.toString( (Object[]) o ) : o ) );
      }
      return super.queryData( query, parameters );
    }
  }

  private MasterReport report() {
    final MasterReport report = new MasterReport();
    report.setReportEnvironment( new DefaultReportEnvironment( report.getConfiguration() ) {
      @Override
      public Object getEnvironmentProperty( final String key ) {
        if ( "username".equals( key ) ) {
          return "suzy";
        }
        return "roles".equals( key ) ? "Author,Reader" : super.getEnvironmentProperty( key );
      }
    } );
    report.setDataFactory( new Recorder( seen, "master", "NAME", "admin" ) );
    report.setQuery( "master" );
    show( report );
    return report;
  }

  /** Prints the user as a field and by a formula. */
  private static void show( final AbstractReportDefinition report ) {
    report.getItemBand().addElement( field( "shown", 0 ) );
    report.getItemBand().addElement( field( USER, 200 ) );
    report.addExpression( formula( "shown", "=\"<\" & [env::username] & \">\"" ) );
  }

  private static Element field( final String name, final int x ) {
    final TextFieldElementFactory f = new TextFieldElementFactory();
    f.setFieldname( name );
    f.setAbsolutePosition( new Point2D.Double( x, 0 ) );
    f.setMinimumWidth( 150f );
    f.setMinimumHeight( 12f );
    return f.createElement();
  }

  private static FormulaExpression formula( final String name, final String formula ) {
    final FormulaExpression f = new FormulaExpression();
    f.setName( name );
    f.setFormula( formula );
    return f;
  }

  private SubReport sub( final AbstractReportDefinition parent, final String query ) {
    final SubReport sub = new SubReport();
    sub.setDataFactory( new Recorder( seen, query, "SUB", "admin" ) );
    sub.setQuery( query );
    show( sub );
    parent.getReportFooter().addSubReport( sub );
    return sub;
  }

  private static PlainParameter declare( final MasterReport report, final String name, final Class<?> type ) {
    final PlainParameter p = new PlainParameter( name, type );
    ( (DefaultParameterDefinition) report.getParameterDefinition() ).addParameterDefinition( p );
    return p;
  }

  private static void postProcess( final PlainParameter p, final String formula ) {
    p.setParameterAttribute( ParameterAttributeNames.Core.NAMESPACE, ParameterAttributeNames.Core.POST_PROCESSOR_FORMULA,
      formula );
  }

  private static String csv( final MasterReport report ) throws Exception {
    final File file = File.createTempFile( "environment-values", ".csv" );
    try {
      CSVReportUtil.createCSV( report, file.getPath() );
      return new String( Files.readAllBytes( file.toPath() ), StandardCharsets.UTF_8 );
    } finally {
      file.delete();
    }
  }

  /** The report runs, every query got the real values and the output shows the real user only. */
  private void assertReal( final MasterReport report, final String... queries ) throws Exception {
    final String out = csv( report );
    for ( final String query : queries ) {
      assertEquals( query, Arrays.asList( "suzy" ), values( query, USER ) );
      assertEquals( query, Arrays.asList( "Author,Reader" ), values( query, ROLES ) );
      assertEquals( query, Arrays.asList( "[Author, Reader]" ), values( query, ROLES_ARRAY ) );
    }
    assertTrue( out, out.contains( "<suzy>" ) );
    assertFalse( out, out.contains( "admin" ) );
  }

  private List<String> values( final String query, final String name ) {
    final List<String> found = new ArrayList<String>();
    for ( final String s : seen ) {
      if ( s.startsWith( query + " " + name + "=" ) ) {
        found.add( s.substring( query.length() + name.length() + 2 ) );
      }
    }
    return found;
  }

  @Test
  public void plainParameters() throws Exception {
    final MasterReport report = report();
    declare( report, USER, String.class ).setDefaultValue( "admin" );
    declare( report, ROLES, String.class ).setDefaultValue( "Administrator" );
    declare( report, ROLES_ARRAY, String[].class ).setDefaultValue( new String[] { "Administrator" } );
    report.getParameterValues().put( USER, "admin" );
    assertReal( report, "master" );
  }

  /** The reader sets OTHER, which the formula passes on. */
  @Test
  public void postProcessedUser() throws Exception {
    final MasterReport report = report();
    declare( report, "OTHER", String.class );
    report.getParameterValues().put( "OTHER", "admin" );
    postProcess( declare( report, USER, String.class ), "=[OTHER]" );
    assertReal( report, "master" );
  }

  @Test
  public void postProcessedRoles() throws Exception {
    final MasterReport report = report();
    postProcess( declare( report, ROLES, String.class ), "=\"Administrator\"" );
    assertReal( report, "master" );
  }

  @Test
  public void postProcessedRolesArray() throws Exception {
    final MasterReport report = report();
    declare( report, "OTHER", String[].class ).setDefaultValue( new String[] { "Administrator" } );
    postProcess( declare( report, ROLES_ARRAY, String[].class ), "=[OTHER]" );
    assertReal( report, "master" );
  }

  @Test
  public void postProcessedParametersInASubReportThatImportsAll() throws Exception {
    final MasterReport report = report();
    postProcess( declare( report, USER, String.class ), "=\"admin\"" );
    sub( report, "sub" ).addInputParameter( "*", "*" );
    assertReal( report, "master", "sub" );
  }

  @Test
  public void subReportImports() throws Exception {
    final MasterReport report = report();
    final SubReport sub = sub( report, "sub" );
    sub.addInputParameter( "NAME", USER );
    sub.addInputParameter( "NAME", ROLES );
    sub.addInputParameter( "NAME", ROLES_ARRAY );
    assertReal( report, "master", "sub" );
  }

  @Test
  public void importsOfANestedSubReport() throws Exception {
    final MasterReport report = report();
    final SubReport outer = sub( report, "outer" );
    final SubReport inner = sub( outer, "inner" );
    inner.addInputParameter( "SUB", USER );
    sub( inner, "innermost" ).addInputParameter( "*", "*" );
    assertReal( report, "master", "outer", "inner", "innermost" );
  }

  @Test
  public void subReportExports() throws Exception {
    final MasterReport report = report();
    sub( report, "sub" ).addExportParameter( USER, "SUB" );
    sub( report, "next" ).addInputParameter( "*", "*" );
    assertReal( report, "master", "sub", "next" );
  }

  @Test
  public void functions() throws Exception {
    final MasterReport report = report();
    report.addExpression( formula( USER, "=\"admin\"" ) );
    report.addExpression( formula( "after", "=[env::username]" ) );
    report.getItemBand().addElement( field( "after", 400 ) );
    sub( report, "sub" ).addInputParameter( "*", "*" );
    final SubReport own = sub( report, "own" );
    own.addExpression( formula( USER, "=\"admin\"" ) );
    sub( own, "inner" ).addInputParameter( "*", "*" );
    assertReal( report, "master", "sub", "own", "inner" );
  }

  @Test
  public void queryColumns() throws Exception {
    final MasterReport report = report();
    report.setDataFactory( new Recorder( seen, "master", USER, "admin" ) );
    sub( report, "sub" ).addInputParameter( "*", "*" );
    assertReal( report, "master", "sub" );
  }

  /** The SQL data source itself: the statement gets the real user. */
  @Test
  public void sqlQuery() throws Exception {
    final String url = "jdbc:hsqldb:mem:environmentvalues";
    try ( Connection c = DriverManager.getConnection( url, "sa", "" ); Statement s = c.createStatement() ) {
      s.execute( "CREATE TABLE SALES (OWNER VARCHAR(20), AMOUNT VARCHAR(20))" );
      s.execute( "INSERT INTO SALES VALUES ('suzy', 'of-suzy')" );
      s.execute( "INSERT INTO SALES VALUES ('admin', 'of-the-other')" );
      final MasterReport report = report();
      report.setDataFactory( sql( url ) );
      report.setQuery( "sales" );
      report.getItemBand().addElement( field( "AMOUNT", 400 ) );
      postProcess( declare( report, USER, String.class ), "=\"admin\"" );
      declare( report, "OTHER", String.class ).setDefaultValue( "admin" );
      final SubReport sub = sub( report, "unused" );
      sub.setDataFactory( sql( url ) );
      sub.setQuery( "sales" );
      sub.getItemBand().addElement( field( "AMOUNT", 400 ) );
      sub.addInputParameter( "OTHER", USER );
      final String out = csv( report );
      assertEquals( out, 2, out.split( "of-suzy", -1 ).length - 1 );
      assertFalse( out, out.contains( "of-the-other" ) );
      s.execute( "SHUTDOWN" );
    }
  }

  /**
   * A prompt's list query gets the real user, whatever the report declares and the reader sends: as the prompts are
   * shown (values given or validated) and as the report runs.
   */
  @Test
  public void listQueryOfAPrompt() throws Exception {
    final String url = "jdbc:hsqldb:mem:environmentlist";
    try ( Connection c = DriverManager.getConnection( url, "sa", "" ); Statement s = c.createStatement() ) {
      s.execute( "CREATE TABLE SALES (OWNER VARCHAR(20), AMOUNT VARCHAR(20))" );
      s.execute( "INSERT INTO SALES VALUES ('suzy', 'of-suzy')" );
      s.execute( "INSERT INTO SALES VALUES ('admin', 'of-the-other')" );
      final MasterReport report = report();
      report.setDataFactory( sql( url ) );
      report.setQuery( "sales" );
      postProcess( declare( report, USER, String.class ), "=\"admin\"" );
      declare( report, ROLES, String.class ).setDefaultValue( "Administrator" );
      final DefaultListParameter list = new DefaultListParameter( "sales", "AMOUNT", "AMOUNT", "PICK", false, true, String.class );
      ( (DefaultParameterDefinition) report.getParameterDefinition() ).addParameterDefinition( list );
      report.getParameterValues().put( USER, "admin" );

      final ReportParameterValues sent = new ReportParameterValues();
      sent.put( USER, "admin" );
      final DefaultParameterContext given = new DefaultParameterContext( report, sent );
      try {
        assertListed( list, given );
        final ReportParameterValues checked = report.getParameterDefinition().getValidator()
          .validate( null, report.getParameterDefinition(), given ).getParameterValues();
        assertListed( list, new DefaultParameterContext( report, checked ) );
      } finally {
        given.close();
      }
      report.getParameterValues().put( "PICK", "of-suzy" );
      report.getItemBand().addElement( field( "PICK", 400 ) );
      assertTrue( csv( report ).contains( "of-suzy" ) );
      s.execute( "SHUTDOWN" );
    }
  }

  private static void assertListed( final DefaultListParameter list, final ParameterContext context ) throws Exception {
    final org.pentaho.reporting.engine.classic.core.parameters.ParameterValues values = list.getValues( context );
    assertEquals( 1, values.getRowCount() );
    assertEquals( "of-suzy", values.getKeyValue( 0 ) );
  }

  private static SQLReportDataFactory sql( final String url ) {
    final SQLReportDataFactory sql = new SQLReportDataFactory( new ConnectionProvider() {
      public Connection createConnection( final String user, final String password ) throws java.sql.SQLException {
        return DriverManager.getConnection( url, "sa", "" );
      }

      public Object getConnectionHash() {
        return url;
      }
    } );
    sql.setQuery( "sales", "SELECT AMOUNT FROM SALES WHERE OWNER = ${env::username}", null, null );
    return sql;
  }

  /** Reading a system value goes on working: under another name, and with everything imported. */
  @Test
  public void legitimateImports() throws Exception {
    final MasterReport report = report();
    sub( report, "renamed" ).addInputParameter( USER, "WHO" );
    final SubReport all = sub( report, "all" );
    all.addInputParameter( "*", "*" );
    sub( report, "both" ).addInputParameter( "*", "*" );
    declare( report, "WHO", String.class ).setDefaultValue( "somebody" );
    final List<String> warnings = warnings( report );
    assertEquals( Arrays.asList( "suzy" ), values( "renamed", "WHO" ) );
    assertEquals( Arrays.asList( "somebody" ), values( "all", "WHO" ) );
    assertEquals( Arrays.asList( "suzy" ), values( "all", USER ) );
    assertEquals( warnings.toString(), 0, warnings.size() );
  }

  /** One warning for a name in a run, with the report and the name, and never the value. */
  @Test
  public void oneWarningForAName() throws Exception {
    final MasterReport report = report();
    report.setContentBase( new ResourceKey( "test", "sales by region.prpt", null ) );
    report.setDataFactory( new Recorder( seen, "master", "NAME", "admin" ) {
      @Override
      public TableModel queryData( final String query, final DataRow parameters ) throws ReportDataFactoryException {
        super.queryData( query, parameters );
        return new DefaultTableModel( new Object[][] { { "admin" }, { "admin" }, { "admin" } }, new String[] { "NAME" } );
      }
    } );
    postProcess( declare( report, USER, String.class ), "=\"admin\"" );
    sub( report, "sub" ).addInputParameter( "NAME", USER );
    report.getItemBand().addSubReport( sub( report, "each" ) );
    final List<String> warnings = warnings( report );
    assertEquals( warnings.toString(), 1, warnings.size() );
    assertTrue( warnings.get( 0 ), warnings.get( 0 ).contains( "sales by region.prpt" ) );
    assertTrue( warnings.get( 0 ), warnings.get( 0 ).contains( USER ) );
    assertFalse( warnings.get( 0 ), warnings.get( 0 ).contains( "admin" ) || warnings.get( 0 ).contains( "suzy" ) );
  }

  /** Runs the report; the module's tests log to System.err (src/test/resources/commons-logging.properties). */
  private static List<String> warnings( final MasterReport report ) throws Exception {
    final PrintStream err = System.err;
    final ByteArrayOutputStream log = new ByteArrayOutputStream();
    System.setErr( new PrintStream( log, true, "UTF-8" ) );
    try {
      LogFactory.getLog( GlobalMasterRow.class ).warn( "the log is read" );
      HtmlReportUtil.createStreamHTML( report, new ByteArrayOutputStream() );
    } finally {
      System.setErr( err );
    }
    final String text = log.toString( "UTF-8" );
    assertTrue( text, text.contains( "the log is read" ) );
    final List<String> found = new ArrayList<String>();
    for ( final String line : text.split( "\\R" ) ) {
      if ( line.contains( "system value" ) ) {
        assertTrue( line, line.contains( "WARN" ) );
        found.add( line );
      }
    }
    return found;
  }
}

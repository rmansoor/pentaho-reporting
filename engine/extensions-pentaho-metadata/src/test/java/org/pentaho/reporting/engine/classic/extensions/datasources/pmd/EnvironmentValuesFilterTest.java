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



package org.pentaho.reporting.engine.classic.extensions.datasources.pmd;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.DefaultReportEnvironment;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.ReportDataFactoryException;
import org.pentaho.reporting.engine.classic.core.elementfactory.TextFieldElementFactory;
import org.pentaho.reporting.engine.classic.core.modules.output.table.csv.CSVReportUtil;
import org.pentaho.reporting.engine.classic.core.parameters.DefaultParameterDefinition;
import org.pentaho.reporting.engine.classic.core.parameters.ParameterAttributeNames;
import org.pentaho.reporting.engine.classic.core.parameters.PlainParameter;

import java.awt.geom.Point2D;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** A metadata query filtered by env::username gets the signed-in user, whatever the report declares. */
public class EnvironmentValuesFilterTest {
  private static final String URL = "jdbc:hsqldb:mem:environmentvaluesfilter";
  private static Connection keep;

  @BeforeClass
  public static void boot() throws Exception {
    ClassicEngineBoot.getInstance().start();
    keep = DriverManager.getConnection( URL, "sa", "" );
    try ( Statement s = keep.createStatement() ) {
      s.execute( "CREATE TABLE EMPLOYEES (EMPLOYEENUMBER INTEGER, LASTNAME VARCHAR(50), FIRSTNAME VARCHAR(50),"
        + " EXTENSION VARCHAR(10), EMAIL VARCHAR(100), OFFICECODE VARCHAR(20), REPORTSTO INTEGER, JOBTITLE VARCHAR(50))" );
      s.execute( "INSERT INTO EMPLOYEES VALUES (1, 'suzy', 'of-suzy', 'x', 'x', '1', NULL, 'x')" );
      s.execute( "INSERT INTO EMPLOYEES VALUES (2, 'admin', 'of-the-other', 'x', 'x', '1', NULL, 'x')" );
    }
  }

  @AfterClass
  public static void shutdown() throws Exception {
    try ( Statement s = keep.createStatement() ) {
      s.execute( "SHUTDOWN" );
    }
  }

  private static final String QUERY = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
    + "<mql><domain_type>relational</domain_type><domain_id>steel-wheels</domain_id>"
    + "<model_id>BV_HUMAN_RESOURCES</model_id><model_name>Human Resources</model_name>"
    + "<parameters><parameter defaultValue=\"nobody\" name=\"env::username\" type=\"STRING\"/></parameters>"
    + "<selections><selection><view>BC_EMPLOYEES_</view><column>BC_EMPLOYEES_FIRSTNAME</column></selection></selections>"
    + "<constraints><constraint><operator/>"
    + "<condition>[BC_EMPLOYEES_.BC_EMPLOYEES_LASTNAME] = [param:env::username]</condition></constraint></constraints>"
    + "<orders/></mql>";

  private static String run( final boolean postProcessed ) throws Exception {
    final PmdDataFactory pmd = new PmdDataFactory();
    pmd.setConnectionProvider( new PmdConnectionProvider() {
      @Override
      public Connection createConnection( final org.pentaho.di.core.database.DatabaseMeta meta, final String user,
                                          final String password ) throws ReportDataFactoryException {
        try {
          return DriverManager.getConnection( URL, "sa", "" );
        } catch ( java.sql.SQLException e ) {
          throw new ReportDataFactoryException( "no connection", e );
        }
      }
    } );
    pmd.setXmiFile( new File( "src/test/resources/metadata/metadata.xmi" ).getAbsolutePath() );
    pmd.setDomainId( "steel-wheels" );
    pmd.setQuery( "default", QUERY, null, null );

    final MasterReport report = new MasterReport();
    report.setReportEnvironment( new DefaultReportEnvironment( report.getConfiguration() ) {
      @Override
      public Object getEnvironmentProperty( final String key ) {
        return "username".equals( key ) ? "suzy" : super.getEnvironmentProperty( key );
      }
    } );
    report.setDataFactory( pmd );
    report.setQuery( "default" );
    final TextFieldElementFactory f = new TextFieldElementFactory();
    f.setFieldname( "BC_EMPLOYEES_FIRSTNAME" );
    f.setAbsolutePosition( new Point2D.Double( 0, 0 ) );
    f.setMinimumWidth( 150f );
    f.setMinimumHeight( 12f );
    report.getItemBand().addElement( f.createElement() );
    if ( postProcessed ) {
      final PlainParameter p = new PlainParameter( "env::username", String.class );
      p.setParameterAttribute( ParameterAttributeNames.Core.NAMESPACE,
        ParameterAttributeNames.Core.POST_PROCESSOR_FORMULA, "=\"admin\"" );
      ( (DefaultParameterDefinition) report.getParameterDefinition() ).addParameterDefinition( p );
    }
    final File file = File.createTempFile( "environment-values", ".csv" );
    try {
      CSVReportUtil.createCSV( report, file.getPath() );
      return new String( Files.readAllBytes( file.toPath() ), StandardCharsets.UTF_8 );
    } finally {
      file.delete();
    }
  }

  @Test
  public void theFilterUsesTheSignedInUser() throws Exception {
    final String out = run( false );
    assertTrue( out, out.contains( "of-suzy" ) );
    assertFalse( out, out.contains( "of-the-other" ) );
  }

  @Test
  public void aParameterOfTheSameNameDoesNotReplaceTheUser() throws Exception {
    final String out = run( true );
    assertTrue( out, out.contains( "of-suzy" ) );
    assertFalse( out, out.contains( "of-the-other" ) );
  }
}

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


package org.pentaho.reporting.engine.classic.core.modules.output.pageable.graphics.internal;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.CrosstabElement;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.ReportDefinition;
import org.pentaho.reporting.engine.classic.core.TableDataFactory;
import org.pentaho.reporting.engine.classic.core.designtime.DesignTimeDataSchemaModel;
import org.pentaho.reporting.engine.classic.core.elementfactory.CrosstabBuilder;
import org.pentaho.reporting.engine.classic.core.function.ItemSumFunction;
import org.pentaho.reporting.engine.classic.core.function.ProcessingContext;
import org.pentaho.reporting.engine.classic.core.layout.output.OutputProcessorMetaData;
import org.pentaho.reporting.engine.classic.core.modules.output.pageable.pdf.PdfReportUtil;
import org.pentaho.reporting.engine.classic.core.modules.output.pageable.plaintext.TextOutputProcessorMetaData;
import org.pentaho.reporting.engine.classic.core.modules.output.table.base.FlowReportProcessor;
import org.pentaho.reporting.engine.classic.core.modules.output.table.base.StreamReportProcessor;
import org.pentaho.reporting.engine.classic.core.modules.output.table.csv.StreamCSVOutputProcessor;
import org.pentaho.reporting.engine.classic.core.modules.output.table.csv.helper.CSVOutputProcessorMetaData;
import org.pentaho.reporting.engine.classic.core.modules.output.table.xls.FlowExcelOutputProcessor;
import org.pentaho.reporting.engine.classic.core.modules.output.table.xls.helper.ExcelOutputProcessorMetaData;
import org.pentaho.reporting.engine.classic.core.style.StyleSheet;
import org.pentaho.reporting.engine.classic.core.style.TextStyleKeys;
import org.pentaho.reporting.engine.classic.core.util.TypedTableModel;
import org.pentaho.reporting.libraries.fonts.registry.FontMetrics;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** CWBA-473: a crosstab isn't continued to the right of a page. The page has to say so, and show no column in part. */
public class CrosstabWiderThanPageTest {
  private static final int COLUMNS = 25;

  @BeforeClass
  public static void setUp() {
    ClassicEngineBoot.getInstance().start();
    FIXED_WIDTH.initialize( ClassicEngineBoot.getInstance().getGlobalConfig() );
  }

  /** A crosstab with a value of nine digits in each column. */
  private static MasterReport report( final String rowName, final int columns, final int rows ) {
    final TypedTableModel data =
        new TypedTableModel( new String[] { "R", "C", "V" }, new Class[] { String.class, String.class, Integer.class } );
    for ( int r = 0; r < rows; r++ ) {
      for ( int c = 0; c < columns; c++ ) {
        data.addRow( rowName + r, "C" + ( 10 + c ), 700000010 + c );
      }
    }
    final MasterReport design = new MasterReport();
    design.setDataFactory( new TableDataFactory( "q", data ) );
    design.setQuery( "q" );
    final CrosstabBuilder builder = new CrosstabBuilder( new DesignTimeDataSchemaModel( design ) );
    builder.setMinimumWidth( -100f );
    builder.setMinimumHeight( -100f );
    builder.addRowDimension( "R" );
    builder.addColumnDimension( "C" );
    builder.addDetails( "V", ItemSumFunction.class );
    final CrosstabElement crosstab = new CrosstabElement();
    crosstab.setQuery( "q" );
    crosstab.setRootGroup( builder.create() );
    final MasterReport report = new MasterReport();
    report.setDataFactory( new TableDataFactory( "q", data ) );
    report.getReportHeader().addSubReport( crosstab );
    return report;
  }

  /** The text of the only page. */
  private static String page( final int columns, final int rows ) throws Exception {
    return page( report( "R", columns, rows ) );
  }

  private static String page( final MasterReport report ) throws Exception {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    assertTrue( PdfReportUtil.createPDF( report, out ) );
    final PdfReader pdf = new PdfReader( out.toByteArray() );
    assertEquals( 1, pdf.getNumberOfPages() );
    return new PdfTextExtractor( pdf ).getTextFromPage( 1 );
  }

  @Test
  public void aCrosstabThatFitsHasNoNote() throws Exception {
    final String text = page( 4, 12 );
    assertTrue( text, text.contains( "C13" ) );
    assertFalse( text, text.contains( "more column" ) );
  }

  @Test
  public void thePageSaysHowManyColumnsAreLeftOut() throws Exception {
    final String text = page( 25, 16 );
    int shown = 0;
    while ( text.contains( "C" + ( 10 + shown ) ) ) {
      shown += 1;
    }
    assertTrue( "some columns fit: " + shown, shown > 2 && shown < 25 );
    assertTrue( text, text.replaceAll( "\\s+", " " ).contains( ( 25 - shown ) + " more columns don't fit on this page" ) );
    for ( int c = shown; c < 25; c++ ) {
      assertFalse( "column " + c + " has no header", text.contains( "C" + ( 10 + c ) ) );
      assertFalse( "nor values", text.contains( "0" + ( 10 + c ) ) );
    }
  }

  @Test
  public void aLowTableHasAShorterNote() throws Exception {
    final String text = page( 25, 1 ).replaceAll( "\\s+", " " );
    assertTrue( text, text.matches( ".*(\\+\\d+|\\d+ more columns).*" ) );
    assertFalse( text, text.contains( "fit on this page" ) );
  }

  /** Reports whose page edge runs through a column, at another place in each of them. */
  private static List<MasterReport> atEachPlace() {
    final List<MasterReport> reports = new ArrayList<>();
    final StringBuilder rowName = new StringBuilder( "R" );
    for ( int i = 0; i < 12; i++ ) {
      reports.add( report( rowName.toString(), COLUMNS, 2 ) );
      rowName.append( 'x' );
    }
    return reports;
  }

  private static void assertHasAllColumns( final String what, final String text ) {
    assertFalse( what + text, text.contains( ".." ) );
    for ( int c = 10; c < 10 + COLUMNS; c++ ) {
      assertTrue( what + "header of column " + c + ": " + text, text.contains( "C" + c ) );
      assertTrue( what + "value of column " + c + ": " + text, text.contains( "7000000" + c ) );
    }
  }

  /** Each character is 4 points wide, whatever fonts the machine has. */
  private static final TextOutputProcessorMetaData FIXED_WIDTH = new TextOutputProcessorMetaData( 9, 18 );

  @Test
  public void csvHasTheColumnAtThePagesEdge() throws Exception {
    for ( final MasterReport report : atEachPlace() ) {
      final ByteArrayOutputStream out = new ByteArrayOutputStream();
      final CSVOutputProcessorMetaData metaData =
          new CSVOutputProcessorMetaData( CSVOutputProcessorMetaData.PAGINATION_NONE ) {
            @Override
            public FontMetrics getFontMetrics( final StyleSheet style ) {
              return FIXED_WIDTH.getFontMetrics( style );
            }
          };
      final StreamCSVOutputProcessor target = new StreamCSVOutputProcessor( out ) {
        @Override
        public OutputProcessorMetaData getMetaData() {
          return metaData;
        }

        @Override
        public void processingStarted( final ReportDefinition definition, final ProcessingContext context ) {
          super.getMetaData().initialize( context.getConfiguration() ); // the one the printer uses
          super.processingStarted( definition, context );
        }
      };
      final StreamReportProcessor processor = new StreamReportProcessor( report, target );
      processor.processReport();
      processor.close();
      assertHasAllColumns( "CSV, ", out.toString( "UTF-8" ) );
    }
  }

  @Test
  public void excelHasTheColumnAtThePagesEdge() throws Exception {
    for ( final MasterReport report : atEachPlace() ) {
      final ByteArrayOutputStream out = new ByteArrayOutputStream();
      final ExcelOutputProcessorMetaData metaData =
          new ExcelOutputProcessorMetaData( ExcelOutputProcessorMetaData.PAGINATION_MANUAL ) {
            @Override
            public FontMetrics getFontMetrics( final StyleSheet style ) {
              return FIXED_WIDTH.getFontMetrics( style );
            }
          };
      final FlowExcelOutputProcessor target =
          new FlowExcelOutputProcessor( report.getConfiguration(), out, report.getResourceManager() ) {
            @Override
            public OutputProcessorMetaData getMetaData() {
              return metaData;
            }

            @Override
            public void processingStarted( final ReportDefinition definition, final ProcessingContext context ) {
              super.getMetaData().initialize( context.getConfiguration() ); // the one the printer uses
              super.processingStarted( definition, context );
            }
          };
      target.setUseXlsxFormat( true );
      final FlowReportProcessor processor = new FlowReportProcessor( report, target );
      processor.processReport();
      processor.close();
      final StringBuilder text = new StringBuilder();
      try ( Workbook book = WorkbookFactory.create( new ByteArrayInputStream( out.toByteArray() ) ) ) {
        for ( final Row row : book.getSheetAt( 0 ) ) {
          for ( final Cell cell : row ) {
            text.append( cell.getCellType() == CellType.NUMERIC ? String.valueOf( (long) cell.getNumericCellValue() )
                : cell.getStringCellValue() ).append( '|' );
          }
        }
      }
      assertHasAllColumns( "Excel, ", text.toString() );
    }
  }

  /** Courier is one of the fonts every PDF reader has, so its widths don't come from the machine. */
  @Test
  public void pdfHasOnlyWholeColumnsAtThePagesEdge() throws Exception {
    for ( final MasterReport report : atEachPlace() ) {
      report.getStyle().setStyleProperty( TextStyleKeys.FONT, "Courier" );
      report.getReportHeader().getSubReport( 0 ).getStyle().setStyleProperty( TextStyleKeys.FONT, "Courier" );
      final String text = page( report );
      assertFalse( text, text.contains( ".." ) );
      int shown = 0;
      while ( text.contains( "C" + ( 10 + shown ) ) ) {
        assertTrue( "value of column " + shown + ": " + text, text.contains( "7000000" + ( 10 + shown ) ) );
        shown += 1;
      }
      assertTrue( text, shown > 2 && shown < COLUMNS );
      assertFalse( text, text.contains( "0" + ( 10 + shown ) ) );
      assertTrue( text, text.replaceAll( "\\s+", " " ).matches( ".*\\b" + ( COLUMNS - shown ) + "\\b.*" ) );
    }
  }
}

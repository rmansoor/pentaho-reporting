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



package org.pentaho.plugin.jfreereport.reportcharts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Font;

import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.data.category.DefaultCategoryDataset;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.function.ExpressionRuntime;
import org.pentaho.reporting.engine.classic.core.function.ProcessingContext;
import org.pentaho.reporting.engine.classic.core.metadata.ExpressionMetaData;
import org.pentaho.reporting.engine.classic.core.metadata.ExpressionRegistry;

/**
 * CWBA-488: rangeUpperMargin leaves room above the longest bar without a post-processing script. Unset, a chart's axis
 * is exactly what it was before the property existed.
 */
public class RangeUpperMarginTest {
  /** The Top Customers sample's largest bar (CWBA-488), with three smaller ones. */
  private static final double[] VALUES = { 860910, 847898, 575833, 3002212 };

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  private static CategoryPlot plot() {
    DefaultCategoryDataset data = new DefaultCategoryDataset();
    for ( int i = 0; i < VALUES.length; i++ ) {
      data.addValue( VALUES[ i ], "Sales", "c" + i );
    }
    return new CategoryPlot( data, new CategoryAxis(), new NumberAxis(), new BarRenderer() );
  }

  /** The bar chart as the sample configures it: auto range, sticky zero, at the given compatibility level. */
  private static BarChartExpression chart( int compatibilityLevel, Double margin ) {
    BarChartExpression e = new BarChartExpression();
    ExpressionRuntime runtime = mock( ExpressionRuntime.class );
    ProcessingContext context = mock( ProcessingContext.class );
    when( runtime.getProcessingContext() ).thenReturn( context );
    when( context.getCompatibilityLevel() ).thenReturn( compatibilityLevel );
    e.setRuntime( runtime );
    e.setAutoRange( true );
    e.setRangeIncludesZero( true );
    e.setRangeStickyZero( true );
    if ( margin != null ) {
      e.setRangeUpperMargin( margin );
    }
    return e;
  }

  private static NumberAxis configured( int compatibilityLevel, Double margin ) {
    CategoryPlot plot = plot();
    chart( compatibilityLevel, margin ).configureRangeAxis( plot, new Font( "SansSerif", Font.PLAIN, 10 ) );
    return (NumberAxis) plot.getRangeAxis();
  }

  private static final int[] LEVELS = { -1, ClassicEngineBoot.computeVersionId( 3, 8, 0 ) };

  @Test
  public void unsetLeavesTheAxisAsBefore() {
    assertNull( new BarChartExpression().getRangeUpperMargin() );
    for ( int level : LEVELS ) {
      // today's axis: JFreeChart's own 5% above the largest bar, which is what clips the sample's labels
      NumberAxis unset = configured( level, null );
      assertEquals( NumberAxis.DEFAULT_UPPER_MARGIN, unset.getUpperMargin(), 0 );
      assertTrue( unset.isAutoRange() );
      assertEquals( 0, unset.getLowerBound(), 0 );
      assertEquals( 3002212 * ( 1 + NumberAxis.DEFAULT_UPPER_MARGIN ), unset.getUpperBound(), 1 );
    }
  }

  @Test
  public void unsetDoesntTouchAMarginSetElsewhere() {
    CategoryPlot plot = plot();
    plot.getRangeAxis().setUpperMargin( 0.17 );
    chart( -1, null ).configureRangeAxis( plot, new Font( "SansSerif", Font.PLAIN, 10 ) );
    assertEquals( 0.17, plot.getRangeAxis().getUpperMargin(), 0 );
  }

  @Test
  public void aMarginMakesRoomAboveTheLargestBarAtEveryLevel() {
    double max = 3002212;
    for ( int level : LEVELS ) {
      NumberAxis unset = configured( level, null );
      NumberAxis room = configured( level, 0.3 );
      assertEquals( 0.3, room.getUpperMargin(), 0 );
      // the auto range adds the margin to the data range once (0 to max, sticky zero)
      assertEquals( max * 1.3, room.getUpperBound(), 1 );
      assertTrue( room.getUpperBound() > unset.getUpperBound() );
      assertEquals( unset.getLowerBound(), room.getLowerBound(), 0 );
      // configuring again (each render pass) does not compound, unlike scaleFactor
      CategoryPlot plot = plot();
      BarChartExpression e = chart( level, 0.3 );
      e.configureRangeAxis( plot, new Font( "SansSerif", Font.PLAIN, 10 ) );
      e.configureRangeAxis( plot, new Font( "SansSerif", Font.PLAIN, 10 ) );
      assertEquals( max * 1.3, plot.getRangeAxis().getUpperBound(), 1 );
    }
  }

  @Test
  public void outOfRangeValuesAreIgnored() {
    for ( double bad : new double[] { -0.1, 1, 5, Double.NaN } ) {
      assertEquals( NumberAxis.DEFAULT_UPPER_MARGIN, configured( -1, bad ).getUpperMargin(), 0 );
    }
  }

  @Test
  public void theReportDesignerAndBundlesKnowTheProperty() {
    for ( String type : new String[] { BarChartExpression.class.getName(), LineChartExpression.class.getName(),
      AreaChartExpression.class.getName(), BarLineChartExpression.class.getName(),
      WaterfallChartExpressions.class.getName() } ) {
      ExpressionMetaData meta = ExpressionRegistry.getInstance().getExpressionMetaData( type );
      assertTrue( type, meta.getPropertyDescription( "rangeUpperMargin" ) != null );
      assertEquals( Double.class, meta.getPropertyDescription( "rangeUpperMargin" ).getPropertyType() );
    }
  }
}

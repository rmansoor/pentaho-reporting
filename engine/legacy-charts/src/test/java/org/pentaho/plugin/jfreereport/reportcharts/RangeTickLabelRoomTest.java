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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartRenderingInfo;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.AxisState;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.NumberTick;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.ui.RectangleEdge;
import org.jfree.ui.RectangleInsets;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.ResourceBundleFactory;
import org.pentaho.reporting.engine.classic.core.function.ExpressionRuntime;
import org.pentaho.reporting.engine.classic.core.function.ProcessingContext;

/**
 * CWBA-902: the value axis' tick labels are centred on their ticks, so in a horizontal chart the label of the last tick
 * reached past the plot's right edge, and the chart image cut it off ("500,0" for 500,000 in Top Customers).
 */
public class RangeTickLabelRoomTest {
  /** The Top Customers sample's Sales chart: three customers and the rest. */
  private static final double[] SALES = { 95657, 94211, 63981, 333579 };
  private static final int WIDTH = 240;
  private static final int HEIGHT = 175;

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  /** The Sales chart as the sample configures it. */
  private static BarChartExpression expression( boolean horizontal ) {
    BarChartExpression e = new BarChartExpression();
    ExpressionRuntime runtime = mock( ExpressionRuntime.class );
    ProcessingContext context = mock( ProcessingContext.class );
    ResourceBundleFactory bundles = mock( ResourceBundleFactory.class );
    when( runtime.getProcessingContext() ).thenReturn( context );
    when( runtime.getResourceBundleFactory() ).thenReturn( bundles );
    when( bundles.getLocale() ).thenReturn( Locale.US );
    when( context.getCompatibilityLevel() ).thenReturn( ClassicEngineBoot.computeVersionId( 3, 8, 0 ) );
    e.setRuntime( runtime );
    e.setHorizontal( horizontal );
    e.setAutoRange( true );
    e.setRangeIncludesZero( true );
    e.setRangeStickyZero( true );
    e.setRangeUpperMargin( 0.5 );
    e.setRangeTickFormatString( "###,###" );
    e.setRangeTickFont( new Font( "SansSerif", Font.PLAIN, 8 ) );
    return e;
  }

  private static JFreeChart chart( boolean horizontal ) {
    DefaultCategoryDataset data = new DefaultCategoryDataset();
    for ( int i = 0; i < SALES.length; i++ ) {
      data.addValue( SALES[ i ], "Sales", "c" + i );
    }
    JFreeChart chart = ChartFactory.createBarChart( null, null, null, data,
      horizontal ? PlotOrientation.HORIZONTAL : PlotOrientation.VERTICAL, false, false, false );
    expression( horizontal ).configureRangeAxis( chart.getCategoryPlot(), new Font( "SansSerif", Font.PLAIN, 10 ) );
    return chart;
  }

  @Test
  public void theLastTickLabelEndsInsideTheChart() {
    JFreeChart chart = chart( true );
    BufferedImage image = new BufferedImage( WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB );
    Graphics2D g2 = image.createGraphics();
    try {
      ChartRenderingInfo info = new ChartRenderingInfo();
      chart.draw( g2, new Rectangle( 0, 0, WIDTH, HEIGHT ), info );
      Rectangle2D dataArea = info.getPlotInfo().getDataArea();

      NumberAxis axis = (NumberAxis) chart.getCategoryPlot().getRangeAxis();
      RectangleEdge edge = RectangleEdge.TOP; // a horizontal chart's value axis, at its default location
      List<?> ticks = axis.refreshTicks( g2, new AxisState(), dataArea, edge );
      NumberTick last = (NumberTick) ticks.get( ticks.size() - 1 );
      assertEquals( "500,000", last.getText() );

      double x = axis.valueToJava2D( last.getValue(), dataArea, edge );
      int width = g2.getFontMetrics( axis.getTickLabelFont() ).stringWidth( last.getText() );
      assertTrue( "the label ends at " + ( x + width / 2.0 ) + ", past the chart's " + WIDTH,
        x + width / 2.0 <= WIDTH );
    } finally {
      g2.dispose();
    }
  }

  @Test
  public void aVerticalChartKeepsItsInsets() {
    RectangleInsets stock = ChartFactory.createBarChart( null, null, null, new DefaultCategoryDataset(),
      PlotOrientation.VERTICAL, false, false, false ).getCategoryPlot().getInsets();
    assertEquals( stock, chart( false ).getCategoryPlot().getInsets() );
  }

  @Test
  public void configuringAgainDoesNotGrowTheInset() {
    JFreeChart chart = chart( true );
    double once = chart.getCategoryPlot().getInsets().getRight();
    expression( true ).configureRangeAxis( chart.getCategoryPlot(), new Font( "SansSerif", Font.PLAIN, 10 ) );
    assertEquals( once, chart.getCategoryPlot().getInsets().getRight(), 0 );
    assertFalse( Double.isNaN( once ) );
  }
}

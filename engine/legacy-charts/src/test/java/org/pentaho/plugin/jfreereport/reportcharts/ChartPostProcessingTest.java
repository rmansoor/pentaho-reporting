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

import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.CategoryPlot;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.testsupport.DebugExpressionRuntime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

/**
 * A chart's post-processing follows the engine's allowScriptEvaluation setting.
 */
public class ChartPostProcessingTest {

  private static final String SETTING = "org.pentaho.reporting.engine.classic.core.allowScriptEvaluation";

  private String previous;

  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  @Before
  public void keepSetting() {
    previous = System.getProperty( SETTING );
  }

  @After
  public void restoreSetting() {
    if ( previous == null ) {
      System.clearProperty( SETTING );
    } else {
      System.setProperty( SETTING, previous );
    }
  }

  @Test
  public void settingOffLeavesTheChartAlone() {
    assertEquals( "original", titleWith( "false" ) );
  }

  @Test
  public void settingOnPostProcessesTheChart() {
    assertEquals( "changed", titleWith( "true" ) );
  }

  private static String titleWith( String setting ) {
    System.setProperty( SETTING, setting );
    assertEquals( "the engine reads the setting", setting,
      ClassicEngineBoot.getInstance().getGlobalConfig().getConfigProperty( SETTING ) );

    BarChartExpression expression = new BarChartExpression();
    expression.setRuntime( new DebugExpressionRuntime() );
    expression.setPostProcessingLanguage( "beanshell" );
    expression.setPostProcessingScript( "chart.setTitle( \"changed\" ); return chart;" );
    JFreeChart chart = new JFreeChart( "original", new CategoryPlot() );
    assertSame( chart, expression.postProcessChart( chart ) );
    return chart.getTitle().getText();
  }
}

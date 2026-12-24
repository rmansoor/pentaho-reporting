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

package org.pentaho.plugin.jfreereport.reportcharts;

import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.MasterReport;
import org.pentaho.reporting.engine.classic.core.modules.output.table.rtf.RTFReportUtil;
import org.pentaho.reporting.libraries.resourceloader.ResourceManager;

import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** CWBA-898: a chart is in the RTF export, as a PNG picture. */
public class ChartRtfExportTest {
  @BeforeClass
  public static void boot() {
    ClassicEngineBoot.getInstance().start();
  }

  @Test
  public void aChartIsInTheRtf() throws Exception {
    URL url = Prd4343Test.class.getResource( "Prd-4343.prpt" ); // one XY line chart
    assertNotNull( url );
    ResourceManager resources = new ResourceManager();
    resources.registerDefaults();
    MasterReport report = (MasterReport) resources.createDirectly( url, MasterReport.class ).getResource();

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    RTFReportUtil.createRTF( report, out );
    String rtf = out.toString( StandardCharsets.ISO_8859_1 );
    int pictures = rtf.split( "\\\\pict", -1 ).length - 1;
    assertTrue( "the chart is in the RTF", pictures >= 1 );
    assertEquals( "every picture is a PNG", pictures, rtf.split( "\\\\pngblip", -1 ).length - 1 );
  }
}

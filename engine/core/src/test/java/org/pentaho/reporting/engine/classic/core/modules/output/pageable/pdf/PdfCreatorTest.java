/* SPDX-FileCopyrightText: 2027 CrossWalk Data
 * SPDX-License-Identifier: LicenseRef-CrossWalk-Proprietary */

package org.pentaho.reporting.engine.classic.core.modules.output.pageable.pdf;

import static org.junit.Assert.assertEquals;

import com.lowagie.text.pdf.PdfReader;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.reporting.engine.classic.core.ClassicEngineBoot;
import org.pentaho.reporting.engine.classic.core.ClassicEngineInfo;
import org.pentaho.reporting.engine.classic.core.MasterReport;

import java.io.ByteArrayOutputStream;

/**
 * CWBA-1493: the PDF's Creator can be set per report with the configuration key
 * {@code org.pentaho.reporting.engine.classic.core.modules.output.pageable.pdf.Creator} (a server sets it to its
 * brand's name). Without the key it stays the engine's name and version.
 */
public class PdfCreatorTest {
  private static final String KEY = "org.pentaho.reporting.engine.classic.core.modules.output.pageable.pdf.Creator";

  @BeforeClass
  public static void setUp() {
    ClassicEngineBoot.getInstance().start();
  }

  private static String creator( final MasterReport report ) throws Exception {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    PdfReportUtil.createPDF( report, out );
    final PdfReader reader = new PdfReader( out.toByteArray() );
    try {
      return (String) reader.getInfo().get( "Creator" );
    } finally {
      reader.close();
    }
  }

  @Test
  public void theCreatorIsTheReportsSetting() throws Exception {
    final MasterReport report = new MasterReport();
    report.getReportConfiguration().setConfigProperty( KEY, "Acme Analytics" );
    assertEquals( "Acme Analytics", creator( report ) );
  }

  @Test
  public void withoutTheSettingTheCreatorIsTheEngine() throws Exception {
    final String engine = ClassicEngineInfo.getInstance().getName() + " version "
      + ClassicEngineInfo.getInstance().getVersion();
    assertEquals( engine, creator( new MasterReport() ) );
  }

  @Test
  public void aBlankSettingIsTheEngine() throws Exception {
    final MasterReport report = new MasterReport();
    report.getReportConfiguration().setConfigProperty( KEY, "  " );
    assertEquals( ClassicEngineInfo.getInstance().getName() + " version "
      + ClassicEngineInfo.getInstance().getVersion(), creator( report ) );
  }
}

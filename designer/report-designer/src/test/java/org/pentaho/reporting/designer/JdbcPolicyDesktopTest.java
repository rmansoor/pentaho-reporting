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

package org.pentaho.reporting.designer;

import org.junit.Test;

import java.io.InputStream;
import java.util.Properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * CWBA-298: the JDBC policy guards reports run on a server; Report Designer runs reports for their author on the
 * author's own machine and connections, so its engine configuration turns the policy off.
 */
public class JdbcPolicyDesktopTest {
  @Test
  public void reportDesignerTurnsTheServerPolicyOff() throws Exception {
    Properties p = new Properties();
    try ( InputStream in = JdbcPolicyDesktopTest.class.getResourceAsStream( "/classic-engine.properties" ) ) {
      assertNotNull( "Report Designer's classic-engine.properties", in );
      p.load( in );
    }
    assertEquals( "OFF", p.getProperty( "org.pentaho.reporting.engine.classic.core.modules.misc.datafactory.sql.JdbcPolicy.Mode" ) );
  }
}

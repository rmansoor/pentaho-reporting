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

package org.pentaho.reporting.engine.classic.extensions.datasources.kettle;

import org.pentaho.reporting.engine.classic.core.ReportDataFactoryException;

/**
 * The server refused to run a report's PDI transformation (CWBA-747). Its message is a sentence for people, saying
 * what an administrator can do; the platform's reporting action shows it as the run's failure reason, and finds it by
 * this class's name.
 */
public class KettleRunRefusedException extends ReportDataFactoryException {
  private static final long serialVersionUID = 1L;

  public KettleRunRefusedException( final String message ) {
    super( message );
  }
}

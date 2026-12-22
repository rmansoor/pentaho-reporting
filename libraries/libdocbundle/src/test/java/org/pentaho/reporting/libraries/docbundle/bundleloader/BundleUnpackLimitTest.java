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

package org.pentaho.reporting.libraries.docbundle.bundleloader;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.pentaho.reporting.libraries.docbundle.LibDocBundleBoot;
import org.pentaho.reporting.libraries.resourceloader.ResourceKey;
import org.pentaho.reporting.libraries.resourceloader.ResourceLoadingException;
import org.pentaho.reporting.libraries.resourceloader.ResourceManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/**
 * Helix CWBA-546: a zip bundle is checked for what it unpacks to before it is unpacked into memory. The zips are made
 * here.
 */
public class BundleUnpackLimitTest {
  private static final int MB = 1024 * 1024;

  @Before
  public void boot() {
    LibDocBundleBoot.getInstance().start();
  }

  @After
  public void clear() {
    System.clearProperty( BundleUnpackLimit.UNPACKED_MB );
    System.clearProperty( BundleUnpackLimit.ENTRIES );
    System.clearProperty( BundleUnpackLimit.RATIO );
  }

  @Test
  public void justUnderAndJustOverTheUnpackedSize() throws Exception {
    System.setProperty( BundleUnpackLimit.UNPACKED_MB, "1" );
    byte[] mimetype = "application/vnd.pentaho.reporting.classic".getBytes( StandardCharsets.UTF_8 );
    BundleUnpackLimit.check( bundle( MB - mimetype.length, false, 1 ) );
    try {
      BundleUnpackLimit.check( bundle( MB - mimetype.length + 1, false, 1 ) );
      fail( "over the limit" );
    } catch ( ResourceLoadingException e ) {
      assertEquals( "The report is larger than 1 MB unpacked, the most a report may be", e.getMessage() );
    }
  }

  @Test
  public void justUnderAndJustOverTheNumberOfFiles() throws Exception {
    System.setProperty( BundleUnpackLimit.ENTRIES, "6" );
    BundleUnpackLimit.check( bundle( 10, false, 5 ) );
    try {
      BundleUnpackLimit.check( bundle( 10, false, 6 ) );
      fail( "over the limit" );
    } catch ( ResourceLoadingException e ) {
      assertEquals( "The report holds more than 6 files, the most a report may hold", e.getMessage() );
    }
  }

  @Test
  public void aFileThatGrowsFarMoreThanReportFilesDoIsRefused() throws Exception {
    byte[] tight = bundle( 8 * MB, true, 1 );
    try {
      BundleUnpackLimit.check( tight );
      fail( "over the ratio" );
    } catch ( ResourceLoadingException e ) {
      assertTrue( e.getMessage(), e.getMessage().startsWith( "A file in the report unpacks to more than 100 times" ) );
    }
    System.setProperty( BundleUnpackLimit.RATIO, "100000" );
    BundleUnpackLimit.check( tight );
  }

  @Test
  public void picturesUnpackToTheirSizeAndPass() throws Exception {
    BundleUnpackLimit.check( bundle( 4 * MB, false, 10 ) );
  }

  @Test
  public void theLoaderChecksBeforeUnpacking() throws Exception {
    ResourceManager manager = new ResourceManager();
    manager.registerDefaults();
    ZipResourceBundleLoader loader = new ZipResourceBundleLoader();
    ResourceKey ok = manager.createKey( bundle( 100, false, 2 ) );
    assertNotNull( loader.loadBundle( manager, ok ) );

    System.setProperty( BundleUnpackLimit.ENTRIES, "2" );
    ResourceKey over = manager.createKey( bundle( 100, false, 2 ) );
    try {
      loader.loadBundle( manager, over );
      fail( "over the limit" );
    } catch ( ResourceLoadingException e ) {
      assertEquals( "The report holds more than 2 files, the most a report may hold", e.getMessage() );
    }
  }

  @Test
  public void badSettingsFallBackToTheDefaults() {
    System.setProperty( BundleUnpackLimit.UNPACKED_MB, "lots" );
    assertEquals( 200, BundleUnpackLimit.setting( BundleUnpackLimit.UNPACKED_MB, 200 ) );
    System.setProperty( BundleUnpackLimit.UNPACKED_MB, "-3" );
    assertEquals( 200, BundleUnpackLimit.setting( BundleUnpackLimit.UNPACKED_MB, 200 ) );
  }

  /** A mimetype entry and {@code files} entries of {@code size} bytes: zeros (deflated) or random (stored). */
  private static byte[] bundle( int size, boolean zeros, int files ) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    Random random = new Random( 11 );
    try ( ZipOutputStream zo = new ZipOutputStream( out ) ) {
      put( zo, "mimetype", "application/vnd.pentaho.reporting.classic".getBytes( StandardCharsets.UTF_8 ), false );
      for ( int i = 0; i < files; i++ ) {
        byte[] data = new byte[ size ];
        if ( !zeros ) {
          random.nextBytes( data );
        }
        put( zo, "resources/file" + i + ".bin", data, zeros );
      }
    }
    return out.toByteArray();
  }

  private static void put( ZipOutputStream zo, String name, byte[] data, boolean deflated ) throws IOException {
    ZipEntry e = new ZipEntry( name );
    if ( !deflated ) {
      e.setMethod( ZipEntry.STORED );
      e.setSize( data.length );
      CRC32 crc = new CRC32();
      crc.update( data );
      e.setCrc( crc.getValue() );
    }
    zo.putNextEntry( e );
    zo.write( data );
    zo.closeEntry();
  }
}

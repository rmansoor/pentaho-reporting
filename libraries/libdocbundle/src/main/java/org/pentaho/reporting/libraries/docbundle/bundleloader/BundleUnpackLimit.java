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

import org.pentaho.reporting.libraries.resourceloader.ResourceLoadingException;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A limit on what a zip bundle (a .prpt) unpacks to, checked before it is unpacked into memory (Helix CWBA-546). The
 * file is read through once with the reader {@link org.pentaho.reporting.libraries.repository.zipreader.ZipReadRepository}
 * uses, and the bytes that come out are counted while reading: the sizes in the zip's headers are not trusted.
 * <p>
 * The limits are system properties, the same ones the Helix platform and the Studio Reports plugin read, with the same
 * defaults:
 * <ul>
 *   <li>{@value #UNPACKED_MB}: the unpacked size of all files together, {@value #MAX_UNPACKED_MB} MB;</li>
 *   <li>{@value #ENTRIES}: the number of files, {@value #MAX_ENTRIES};</li>
 *   <li>{@value #RATIO}: how many times larger one file may get unpacked than packed, {@value #MAX_RATIO}, checked once
 *   that file is over 1 MB unpacked.</li>
 * </ul>
 * Real reports are far below: 4,939 .prpt files measured (Report Designer samples, this engine's test reports) unpack
 * to at most 0.9 MB, with at most 61 files and a ratio of 33.
 */
public final class BundleUnpackLimit {
  public static final String UNPACKED_MB = "helix.prpt.maxUnpackedMB";
  public static final String ENTRIES = "helix.prpt.maxEntries";
  public static final String RATIO = "helix.prpt.maxRatio";

  static final int MAX_UNPACKED_MB = 200;
  static final int MAX_ENTRIES = 10000;
  static final int MAX_RATIO = 100;
  static final int RATIO_FROM = 1024 * 1024;

  private BundleUnpackLimit() {
  }

  /** Reads the whole file and throws, with a message that says which limit, as soon as it is over one. */
  public static void check( final byte[] zip ) throws ResourceLoadingException {
    final long maxUnpacked = setting( UNPACKED_MB, MAX_UNPACKED_MB ) * 1024L * 1024L;
    final int maxEntries = setting( ENTRIES, MAX_ENTRIES );
    final int maxRatio = setting( RATIO, MAX_RATIO );
    final Counting counted = new Counting( new ByteArrayInputStream( zip ) );
    long total = 0;
    int entries = 0;
    final byte[] buf = new byte[ 8192 ];
    try ( ZipInputStream in = new ZipInputStream( counted ) ) {
      for ( ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry() ) {
        if ( ++entries > maxEntries ) {
          throw new ResourceLoadingException( "The report holds more than " + maxEntries + " files, the most a report may hold" );
        }
        final long packedAt = counted.count;
        long size = 0;
        for ( int n = in.read( buf ); n > 0; n = in.read( buf ) ) {
          size += n;
          total += n;
          if ( total > maxUnpacked ) {
            throw new ResourceLoadingException( "The report is larger than " + maxUnpacked / ( 1024 * 1024 )
              + " MB unpacked, the most a report may be" );
          }
          final long packed = Math.max( 1, counted.count - packedAt );
          if ( size > RATIO_FROM && size > packed * maxRatio ) {
            throw new ResourceLoadingException( "A file in the report unpacks to more than " + maxRatio
              + " times its packed size, more than a report's files do" );
          }
        }
      }
    } catch ( IOException e ) {
      // not a readable zip: reading it as a bundle says so
    }
  }

  static int setting( final String name, final int fallback ) {
    final String v = System.getProperty( name );
    if ( v == null || v.trim().length() == 0 ) {
      return fallback;
    }
    try {
      final int n = Integer.parseInt( v.trim() );
      return n > 0 ? n : fallback;
    } catch ( NumberFormatException e ) {
      return fallback;
    }
  }

  /** Counts the bytes read from the packed file. */
  private static final class Counting extends FilterInputStream {
    long count;

    Counting( final InputStream in ) {
      super( in );
    }

    @Override
    public int read() throws IOException {
      final int b = super.read();
      if ( b >= 0 ) {
        count++;
      }
      return b;
    }

    @Override
    public int read( final byte[] b, final int off, final int len ) throws IOException {
      final int n = super.read( b, off, len );
      if ( n > 0 ) {
        count += n;
      }
      return n;
    }

    @Override
    public long skip( final long n ) throws IOException {
      final long s = super.skip( n );
      count += s;
      return s;
    }
  }
}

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

package org.pentaho.reporting.engine.classic.core.modules.output.table.html.helper;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which link targets the HTML output may write (CWBA-297). The same rules as the web Report Designer's
 * {@code org.pentaho.studio.reporting.designer.LinkTargets} (pentaho-studio-reporting), applied when the report
 * renders, so links from data, formulas and desktop-authored reports are covered too: http, https and mailto
 * addresses, relative paths, ?queries and #anchors. A javascript:, vbscript:, data: or file: link would run in the
 * viewer on the Pentaho origin.
 * <p>
 * The scheme is read the way a browser would: after HTML character references are decoded (&amp;#106;, &amp;colon;,
 * &amp;Tab;...) and whitespace, control and invisible characters are removed, case-insensitively.
 * <p>
 * One more shape is allowed: the link the OPENINMANTLETAB formula writes,
 * {@code javascript:top.mantle_openTab('<text>','<text>','<url>')}, exactly as it writes it, and only when its url
 * is itself an allowed link. Anything else in a javascript: link is refused.
 * <p>
 * The src of an img may also be an embedded PNG, JPEG or GIF ({@link #isEmbeddedImage}).
 */
public final class LinkTargets {
  static final Set<String> ALLOWED = Set.of( "http", "https", "mailto" );
  private static final Pattern SCHEME = Pattern.compile( "^([a-zA-Z][a-zA-Z0-9+.\\-]*):" );
  private static final Pattern NUMERIC = Pattern.compile( "&#(?:[xX]([0-9a-fA-F]+)|([0-9]+));?" );
  private static final Pattern NAMED =
    Pattern.compile( "&(colon|tab|newline|nbsp|lpar|rpar|sol|period|comma);?", Pattern.CASE_INSENSITIVE );
  /** A single-quoted JavaScript string as QuoteTextFunction.saveConvert writes it: no bare quote or backslash. */
  private static final String QUOTED = "'((?:[^'\\\\\\r\\n]|\\\\[\\\\'\"&tnrfb])*)'";
  private static final Pattern MANTLE_TAB =
    Pattern.compile( "javascript:top\\.mantle_openTab\\(" + QUOTED + "," + QUOTED + "," + QUOTED + "\\)" );

  /** A whole embedded PNG, JPEG or GIF, written exactly as encoders write it. Not SVG, which is a document. */
  private static final Pattern EMBEDDED_IMAGE =
    Pattern.compile( "data:image/(?:png|jpeg|gif);base64,[A-Za-z0-9+/]++={0,2}+" );

  private LinkTargets() {
  }

  /** Why a link target is refused, or null when it is allowed. */
  public static String reason( final String target ) {
    if ( target == null ) {
      return null;
    }
    final String plain = strip( decode( target ) );
    if ( plain.isEmpty() ) {
      return null;
    }
    final Matcher m = SCHEME.matcher( plain );
    if ( !m.find() ) {
      return null; // a relative path, ?query or #anchor
    }
    final String scheme = m.group( 1 ).toLowerCase( Locale.ROOT );
    return ALLOWED.contains( scheme ) ? null
      : "a link is a web address (http or https), a mailto: address, a path in the server or a #anchor; " + scheme
      + ": links aren't allowed";
  }

  /** True when the HTML output may write this value as a link: an allowed target, or an OPENINMANTLETAB link. */
  public static boolean allowedInOutput( final String target ) {
    return reason( target ) == null || isMantleTab( target );
  }

  /**
   * True for an image embedded as a data: address. Only for the src of an img, where a browser decodes it as a picture;
   * as a link it stays refused. Pages that carry their own images use it (the web reports' HTML export and print layout).
   */
  static boolean isEmbeddedImage( final String source ) {
    return source != null && EMBEDDED_IMAGE.matcher( source ).matches();
  }

  /** The exact link OPENINMANTLETAB writes, with an allowed url. */
  static boolean isMantleTab( final String target ) {
    final Matcher m = MANTLE_TAB.matcher( target );
    if ( !m.matches() ) {
      return false;
    }
    final String url = unescape( m.group( 3 ) );
    return url != null && reason( url ) == null;
  }

  /** Undoes QuoteTextFunction.saveConvert (which never writes \\u), as JavaScript reads the string; null when malformed. */
  private static String unescape( final String s ) {
    final StringBuilder b = new StringBuilder( s.length() );
    for ( int i = 0; i < s.length(); i++ ) {
      final char c = s.charAt( i );
      if ( c != '\\' ) {
        b.append( c );
        continue;
      }
      if ( ++i >= s.length() ) {
        return null;
      }
      final char e = s.charAt( i );
      switch ( e ) {
        case 't': b.append( '\t' ); break;
        case 'n': b.append( '\n' ); break;
        case 'r': b.append( '\r' ); break;
        case 'f': b.append( '\f' ); break;
        case 'b': b.append( '\b' ); break;
        default: b.append( e ); // \\ \' \" \&
      }
    }
    return b.toString();
  }

  /** HTML character references a browser would decode in an href (numeric, and the named ones that build schemes). */
  static String decode( final String s ) {
    String out = s;
    for ( int pass = 0; pass < 3 && out.indexOf( '&' ) >= 0; pass++ ) { // &amp;#106; and the like, a few levels deep
      final Matcher n = NUMERIC.matcher( out );
      final StringBuffer b = new StringBuffer();
      while ( n.find() ) {
        int cp;
        try {
          cp = n.group( 1 ) != null ? Integer.parseInt( n.group( 1 ), 16 ) : Integer.parseInt( n.group( 2 ) );
        } catch ( NumberFormatException e ) {
          cp = 0;
        }
        n.appendReplacement( b,
          Matcher.quoteReplacement( Character.isValidCodePoint( cp ) ? new String( Character.toChars( cp ) ) : "" ) );
      }
      n.appendTail( b );
      final Matcher m = NAMED.matcher( b.toString().replaceAll( "(?i)&amp;", "&" ) );
      final StringBuffer c = new StringBuffer();
      while ( m.find() ) {
        final String r;
        switch ( m.group( 1 ).toLowerCase( Locale.ROOT ) ) {
          case "colon": r = ":"; break;
          case "tab": r = "\t"; break;
          case "newline": r = "\n"; break;
          case "lpar": r = "("; break;
          case "rpar": r = ")"; break;
          case "sol": r = "/"; break;
          case "period": r = "."; break;
          case "comma": r = ","; break;
          default: r = " ";
        }
        m.appendReplacement( c, Matcher.quoteReplacement( r ) );
      }
      m.appendTail( c );
      if ( c.toString().equals( out ) ) {
        break;
      }
      out = c.toString();
    }
    return out;
  }

  /** Without whitespace, control and invisible characters (browsers drop them inside a scheme). */
  static String strip( final String s ) {
    final StringBuilder b = new StringBuilder( s.length() );
    s.codePoints().forEach( c -> {
      final boolean drop = c <= 0x20 || ( c >= 0x7f && c <= 0x9f ) || c == 0xad || ( c >= 0x200b && c <= 0x200f )
        || c == 0x2028 || c == 0x2029 || ( c >= 0x2060 && c <= 0x2064 ) || c == 0xfeff || Character.isWhitespace( c )
        || Character.getType( c ) == Character.FORMAT;
      if ( !drop ) {
        b.appendCodePoint( c );
      }
    } );
    return b.toString();
  }
}

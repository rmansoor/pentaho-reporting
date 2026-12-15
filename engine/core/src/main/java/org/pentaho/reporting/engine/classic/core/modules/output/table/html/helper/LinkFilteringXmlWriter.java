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

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.pentaho.reporting.libraries.xmlns.common.AttributeList;
import org.pentaho.reporting.libraries.xmlns.writer.TagDescription;
import org.pentaho.reporting.libraries.xmlns.writer.XmlWriter;

import java.io.IOException;
import java.io.Writer;
import java.util.Locale;
import java.util.Set;

/**
 * The HTML output's writer (CWBA-297): every attribute that holds a link (href, src, action...) is checked by
 * {@link LinkTargets} as it is written, whatever wrote it: an element's link (href-target from a field, a formula or
 * the report file), an image, an image map area, rich text. A refused link is left out, so an {@code <a>} without its
 * href shows as plain text and an image without its src loads nothing.
 */
public class LinkFilteringXmlWriter extends XmlWriter {

  private static final Log logger = LogFactory.getLog( LinkFilteringXmlWriter.class );

  /** Attributes a browser follows or loads, in lower case. */
  static final Set<String> LINK_ATTRIBUTES = Set.of( "href", "src", "action", "formaction", "xlink:href", "background",
    "poster", "codebase", "cite", "longdesc", "data", "usemap", "lowsrc", "dynsrc", "srcset", "ping" );

  public LinkFilteringXmlWriter( final Writer writer, final TagDescription tagDescription ) {
    super( writer, tagDescription );
  }

  @Override
  public void writeTag( final String namespace, final String name, final String attributeName,
                        final String attributeValue, final boolean close ) throws IOException {
    if ( attributeName != null && isLink( attributeName ) && !allowed( name, attributeName, attributeValue ) ) {
      super.writeTag( namespace, name, close );
      return;
    }
    super.writeTag( namespace, name, attributeName, attributeValue, close );
  }

  @Override
  public void writeTag( final String namespace, final String name, final AttributeList attributes, final boolean close )
    throws IOException {
    super.writeTag( namespace, name, filter( name, attributes ), close );
  }

  /** The attributes without refused links; the same list when nothing is refused. */
  static AttributeList filter( final String tag, final AttributeList attributes ) {
    if ( attributes == null || attributes.isEmpty() ) {
      return attributes;
    }
    AttributeList out = null;
    for ( final AttributeList.AttributeEntry e : attributes.toArray() ) {
      if ( isLink( e.getName() ) && !allowed( tag, e.getName(), e.getValue() ) ) {
        if ( out == null ) {
          out = copy( attributes );
        }
        out.removeAttribute( e.getNamespace(), e.getName() );
      }
    }
    return out == null ? attributes : out;
  }

  private static AttributeList copy( final AttributeList attributes ) {
    final AttributeList out = new AttributeList();
    for ( final AttributeList.AttributeEntry e : attributes.toArray() ) {
      out.setAttribute( e.getNamespace(), e.getName(), e.getValue() );
    }
    return out;
  }

  static boolean isLink( final String attribute ) {
    return LINK_ATTRIBUTES.contains( attribute.toLowerCase( Locale.ROOT ) );
  }

  private static boolean allowed( final String tag, final String attribute, final String value ) {
    final boolean ok = attribute.equalsIgnoreCase( "srcset" ) ? srcsetAllowed( value )
      : LinkTargets.allowedInOutput( value )
        || "img".equalsIgnoreCase( tag ) && "src".equalsIgnoreCase( attribute ) && LinkTargets.isEmbeddedImage( value );
    if ( !ok && logger.isDebugEnabled() ) {
      logger.debug( "HTML output: a link was left out of <" + tag + " " + attribute + ">: " + LinkTargets.reason( value ) );
    }
    return ok;
  }

  /** Each candidate of a srcset ("url 2x, url 300w"). */
  private static boolean srcsetAllowed( final String value ) {
    if ( value == null ) {
      return true;
    }
    for ( final String candidate : value.split( "," ) ) {
      final String url = candidate.trim().split( "\\s+" )[ 0 ];
      if ( LinkTargets.reason( url ) != null ) {
        return false;
      }
    }
    return true;
  }
}

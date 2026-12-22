package org.pentaho.reporting.engine.classic.core.modules.misc.datafactory.sql;

import org.junit.After;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * CWBA-625: the engine finds the platform's connectors by name. A platform whose Connectors class is there but whose
 * connector runtime isn't (a library without the Helix connector plugins) is the same as no platform: reports with a
 * SQL source still run.
 */
public class JdbcPoliciesPlatformTest {
  /** Stands in for the connector runtime the platform's class needs. */
  public static class Runtime {
  }

  /** Stands in for the platform's Connectors: its methods name the runtime's types. */
  public static class Connectors {
    public static List<Map<String, Object>> urlRules() {
      return List.of( Map.of( "id", "duck", "prefixes", List.of( "jdbc:duckdb:" ), "driverClass", "org.duckdb.DuckDBDriver" ) );
    }

    public static Runtime registry() {
      return new Runtime();
    }
  }

  /** Loads {@link Connectors} itself and can't find {@link Runtime}, as a platform without the connector runtime. */
  private static final class WithoutRuntime extends ClassLoader {
    WithoutRuntime() {
      super( JdbcPoliciesPlatformTest.class.getClassLoader() );
    }

    @Override
    protected Class<?> loadClass( String name, boolean resolve ) throws ClassNotFoundException {
      if ( name.equals( Runtime.class.getName() ) ) {
        throw new ClassNotFoundException( name );
      }
      if ( name.equals( Connectors.class.getName() ) ) {
        synchronized ( getClassLoadingLock( name ) ) {
          Class<?> c = findLoadedClass( name );
          if ( c == null ) {
            try ( InputStream in = getParent().getResourceAsStream( name.replace( '.', '/' ) + ".class" ) ) {
              byte[] b = in.readAllBytes();
              c = defineClass( name, b, 0, b.length );
            } catch ( IOException e ) {
              throw new ClassNotFoundException( name, e );
            }
          }
          return c;
        }
      }
      return super.loadClass( name, resolve );
    }
  }

  @After
  public void lookAgain() {
    JdbcPolicies.forgetPlatform();
  }

  @Test
  public void connectorsWithoutTheirRuntimeAreNoPlatform() {
    // without the fix: NoClassDefFoundError for the runtime, and every SQL report fails
    assertEquals( List.of(), JdbcPolicies.platformConnectors( Connectors.class.getName(), new WithoutRuntime() ) );
    // remembered, as when the class isn't there at all
    assertEquals( List.of(), JdbcPolicies.platformConnectors( Connectors.class.getName(), getClass().getClassLoader() ) );
  }

  @Test
  public void aWholePlatformListsItsConnectors() {
    List<JdbcPolicy.ConnectorUrl> found = JdbcPolicies.platformConnectors( Connectors.class.getName(), getClass().getClassLoader() );
    assertEquals( 1, found.size() );
    assertEquals( 1, JdbcPolicies.platformConnectors( Connectors.class.getName(), getClass().getClassLoader() ).size() );
  }

  @Test
  public void noPlatformClassIsNoPlatform() {
    assertTrue( JdbcPolicies.platformConnectors( "org.example.NoSuchConnectors", getClass().getClassLoader() ).isEmpty() );
  }
}

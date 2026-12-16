# Stand-ins for POMs that don't exist

Three of our dependencies' POMs name versions that were never published to Maven Central:
`javax.xml.bind:jaxb-api:2.3.0-b161121.1438`, `com.sun.istack:istack-commons-runtime:3.0.6` and
`com.sun.xml.fastinfoset:FastInfoset:1.2.14`. Maven ignores a missing POM (404), but when Central answers 429 (too many
requests) instead, the build fails. The `server-jars` workflow reads these empty stand-ins, so the question never
reaches Central. Local builds don't use them. The same files are in rmansoor/pentaho-platform.

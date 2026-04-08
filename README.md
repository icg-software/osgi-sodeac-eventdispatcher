# osgi-sodeac-eventdispatcher (incubator)

osgi service to schedule and refire events

## Installation

- runs with Apache Karaf 4.4.10 → OSGi 8.0.0
- `mvn clean install`

### via Karaf commands

```bash
# open karaf console
karaf
```

```bash

# Prerequisites
install -s mvn:org.sodeac/org.sodeac.multichainlist/1.0.1
install -s mvn:org.sodeac/org.sodeac.xuri/1.0.0
install -s mvn:io.dropwizard.metrics/metrics-core/3.2.6

# --- project bundle
install -s mvn:org.sodeac/org.sodeac.eventdispatcher.api/2.0.0-SNAPSHOT
install -s mvn:org.sodeac/org.sodeac.eventdispatcher.common/2.0.0-SNAPSHOT
install -s mvn:org.sodeac/org.sodeac.eventdispatcher.provider/2.0.0-SNAPSHOT
install -s mvn:org.sodeac/org.sodeac.eventdispatcher.extension.jmx/2.0.0-SNAPSHOT
```
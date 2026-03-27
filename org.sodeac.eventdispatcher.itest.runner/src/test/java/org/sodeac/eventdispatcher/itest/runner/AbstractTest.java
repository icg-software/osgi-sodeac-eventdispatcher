/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 *
 * Contributors:
 *     Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.runner;

import static org.ops4j.pax.exam.CoreOptions.bundle;
import static org.ops4j.pax.exam.CoreOptions.cleanCaches;
import static org.ops4j.pax.exam.CoreOptions.maven;
import static org.ops4j.pax.exam.CoreOptions.mavenBundle;
import static org.ops4j.pax.exam.karaf.options.KarafDistributionOption.*;

import java.io.File;

import org.ops4j.pax.exam.Option;
import org.ops4j.pax.exam.karaf.options.LogLevelOption.LogLevel;
import org.ops4j.pax.exam.options.MavenArtifactUrlReference;
import org.ops4j.pax.exam.options.MavenUrlReference;
import org.ops4j.pax.exam.options.ProvisionOption;
import org.ops4j.pax.exam.util.PathUtils;
import org.osgi.framework.Bundle;
import org.sodeac.eventdispatcher.api.IEventDispatcher;

public abstract class AbstractTest
{
    protected boolean testStrictTime = true;

    public static ProvisionOption<?> reactorBundle(final String artifactId, final String version)
    {
        String fileName = String.format("%s/../%s/target/%s-%s.jar", PathUtils.getBaseDir(), artifactId, artifactId, version);

        if(new File(fileName).exists())
        {
            try
            {
                final String url = "file:" + new File(fileName).getCanonicalPath();
                return bundle(url);
            }
            catch (final Exception e)
            {
                e.printStackTrace();
            }
        }
        else
        {
            fileName = String.format("%s/../%s/target/%s-%s-SNAPSHOT.jar", PathUtils.getBaseDir(), artifactId, artifactId, version);

            if(new File(fileName).exists())
            {
                try
                {
                    final String url = "file:" + new File(fileName).getCanonicalPath();
                    return bundle(url);
                }
                catch (final Exception e)
                {
                    e.printStackTrace();
                }
            }
        }
        return null;
    }

    public static String getBundleStateName(final int state)
    {
        switch (state)
        {
        case Bundle.UNINSTALLED:

            return "UNINSTALLED";

        case Bundle.INSTALLED:

            return "INSTALLED";

        case Bundle.RESOLVED:

            return "RESOLVED";

        case Bundle.STARTING:

            return "STARTING";

        case Bundle.STOPPING:

            return "STOPPING";

        case Bundle.ACTIVE:

            return "ACTIVE";
        default:

            return "State " + state;
        }
    }

    public Option[] config()
    {
        final MavenArtifactUrlReference karafUrl = maven()
                .groupId("org.apache.karaf")
                .artifactId("apache-karaf")
                .version("4.2.2")
                .type("zip");

        final MavenUrlReference karafStandardRepo = maven()
                .groupId("org.apache.karaf.features")
                .artifactId("standard")
                .version("4.2.2")
                .classifier("features")
                .type("xml");

        return new Option[]
                {
                        karafDistributionConfiguration()
                                .frameworkUrl(karafUrl)
                                .unpackDirectory(new File("target", "exam"))
                                .useDeployFolder(false),
                        editConfigurationFileExtend
                                (
                                        "etc/org.ops4j.pax.url.mvn.cfg",
                                        "org.ops4j.pax.url.mvn.repositories",
                                        ", https://oss.sonatype.org/content/repositories/snapshots@id=sonatype.snapshots.deploy@snapshots@noreleases"
                                ),
                        // repositories(repository("https://oss.sonatype.org/content/repositories/snapshots@id=sonatype.snapshots.deploy").allowSnapshots().disableReleases()),
                        keepRuntimeFolder(),
                        cleanCaches(true),
                        logLevel(LogLevel.INFO),
                        features(karafStandardRepo, "scr"),
                        mavenBundle("io.dropwizard.metrics", "metrics-core", "3.2.6").start(),
                        mavenBundle("org.easymock", "easymock", "3.4").start(),
                        mavenBundle("org.sodeac", "org.sodeac.common", "0.1.0").start(),
                        mavenBundle("org.sodeac", "org.sodeac.xuri", "1.0.0").start(),
                        mavenBundle("org.sodeac", "org.sodeac.multichainlist", "1.0.1").start(),
                        mavenBundle("com.googlecode.json-simple", "json-simple", "1.1.1").start(),
                        mavenBundle("com.google.guava", "guava", "25.1-jre").start(),
                        reactorBundle("org.sodeac.eventdispatcher.api", "0.9.14").start(),
                        reactorBundle("org.sodeac.eventdispatcher.provider", "0.9.14").start(),
                        reactorBundle("org.sodeac.eventdispatcher.extension.jmx", "0.9.14").start(),
                        reactorBundle("org.sodeac.eventdispatcher.common", "0.9.14").start(),
                        reactorBundle("org.sodeac.eventdispatcher.itest.components", "0.9.0").start()
                };
    }

    public void waitQueueIsUp(final IEventDispatcher eventDispatcher, final String queueId, final long timeOut)
    {
        final long timeOutTimestamp = System.currentTimeMillis() + timeOut;
        while (timeOutTimestamp > System.currentTimeMillis())
        {
            if(eventDispatcher.getQueue(queueId) != null)
            {
                break;

            }
            try { Thread.sleep(108); }catch (final Exception e) { }
        }
    }

    public boolean checkTimeMeasure(final long idealValue, final long realValue, final long absoluteTolerance, final double relativeToleranceInPercent)
    {
        // sometimes travis-ci lacks => running stops for more than on second
        return checkTimeMeasure(idealValue, realValue, absoluteTolerance, relativeToleranceInPercent, 3000);
    }

    public boolean checkTimeMeasure(final long idealValue, final long realValue, final long absoluteTolerance, final double relativeToleranceInPercent, final long notRealtimeSystemOffsetTolerance)
    {
        if(idealValue == realValue)
        {
            return true;
        }

        boolean neg = false;
        long diff = realValue - idealValue;
        if(diff < 0)
        {
            neg = true;
            diff = -1 * diff;
        }
        if(absoluteTolerance > 0)
        {
            if(diff <= absoluteTolerance)
            {
                return true;
            }
            if(!neg)
            {
                if(diff <= (absoluteTolerance + notRealtimeSystemOffsetTolerance))
                {
                    return true;
                }
            }
        }

        if((relativeToleranceInPercent >= 0.0) && (relativeToleranceInPercent <= 100.0))
        {
            final double relDiff = ((idealValue / 100.0) * relativeToleranceInPercent);
            return relDiff <= (double) diff;
        }
        return false;
    }

    public boolean checkMetric(final double idealValue, final double realValue, final double absoluteTolerance, final double relativeToleranceInPercent)
    {
        if(idealValue == realValue)
        {
            return true;
        }

        double diff = realValue - idealValue;
        if(diff < 0)
        {
            diff = -1 * diff;
        }
        if(absoluteTolerance > 0)
        {
            if(diff <= absoluteTolerance)
            {
                return true;
            }
        }

        if((relativeToleranceInPercent >= 0.0) && (relativeToleranceInPercent <= 100.0))
        {
            final double relDiff = ((idealValue / 100.0) * relativeToleranceInPercent);
            return relDiff <= diff;
        }
        return false;
    }

}

/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus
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
import java.io.IOException;

import org.junit.runner.RunWith;
import org.ops4j.pax.exam.Configuration;
import org.ops4j.pax.exam.Option;
import org.ops4j.pax.exam.junit.PaxExam;
import org.ops4j.pax.exam.karaf.options.LogLevelOption.LogLevel;
import org.ops4j.pax.exam.options.MavenArtifactUrlReference;
import org.ops4j.pax.exam.options.MavenUrlReference;
import org.ops4j.pax.exam.options.ProvisionOption;
import org.ops4j.pax.exam.spi.reactors.ExamReactorStrategy;
import org.ops4j.pax.exam.spi.reactors.PerSuite;
import org.ops4j.pax.exam.util.PathUtils;
import org.osgi.framework.Bundle;
import org.sodeac.eventdispatcher.api.IEventDispatcher;

import lombok.val;

@RunWith(PaxExam.class)
@ExamReactorStrategy(PerSuite.class)
public abstract class AbstractIT
{
    public static ProvisionOption<?> reactorBundle(final String artifactId, final String version) throws IOException
    {
        // System.out.println("reactorBundle: artifactId=" + artifactId + ", version=" + version);
        // System.out.println("reactorBundle: baseDir=" + PathUtils.getBaseDir());

        String fileName = String.format("%s/../%s/target/%s-%s.jar", PathUtils.getBaseDir(), artifactId, artifactId, version);
        if(new File(fileName).exists()) { return bundle("file:" + new File(fileName).getCanonicalPath()); }

        fileName = String.format("%s/../%s/target/%s-%s-SNAPSHOT.jar", PathUtils.getBaseDir(), artifactId, artifactId, version);
        if(new File(fileName).exists()) { return bundle("file:" + new File(fileName).getCanonicalPath()); }

        throw new IllegalStateException("Bundle jar not found for artifactId=%s, version=%s, baseDir=%s"
                .formatted(artifactId, version, PathUtils.getBaseDir()));
    }

    public static String getBundleStateName(final int state)
    {
        return switch (state)
        {
            case Bundle.UNINSTALLED -> "UNINSTALLED";
            case Bundle.INSTALLED -> "INSTALLED";
            case Bundle.RESOLVED -> "RESOLVED";
            case Bundle.STARTING -> "STARTING";
            case Bundle.STOPPING -> "STOPPING";
            case Bundle.ACTIVE -> "ACTIVE";
            default -> "State " + state;
        };
    }

    @Configuration
    public static Option[] config() throws IOException
    {

        final MavenArtifactUrlReference karafUrl = maven()
                .groupId("org.apache.karaf")
                .artifactId("apache-karaf")
                .versionAsInProject()
                .type("zip");

        final MavenUrlReference karafStandardRepo = maven()
                .groupId("org.apache.karaf.features")
                .artifactId("standard")
                .versionAsInProject()
                .classifier("features")
                .type("xml");

        val easymock = mavenBundle("org.easymock", "easymock").versionAsInProject();
        val jsonSimple = mavenBundle("com.googlecode.json-simple", "json-simple").versionAsInProject();
        val metrics = mavenBundle("io.dropwizard.metrics", "metrics-core").versionAsInProject();

        val sodeacCommon = mavenBundle("org.sodeac", "org.sodeac.common").versionAsInProject();
        val sodeacMultichainlist = mavenBundle("org.sodeac", "org.sodeac.multichainlist").versionAsInProject();
        val sodeacXuri = mavenBundle("org.sodeac", "org.sodeac.xuri").versionAsInProject();

        val sodeacVersion = System.getProperty("sodeac.version");
        System.out.println("########################################################################################");
        System.out.println(karafUrl);
        System.out.println(karafStandardRepo);
        System.out.println(easymock);
        System.out.println(jsonSimple);
        System.out.println(metrics);
        System.out.println(sodeacCommon);
        System.out.println(sodeacMultichainlist);
        System.out.println(sodeacXuri);
        System.out.println("sodeacVersion=" + sodeacVersion);

        return new Option[]
                {
                        // debugConfiguration("5005", true),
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

                        // other sodeac bundles
                        sodeacCommon.start(),
                        sodeacMultichainlist.start(),
                        sodeacXuri.start(),
                        // necessary bundles
                        metrics.start(),
                        easymock.start(),
                        jsonSimple.start(),
                        // project bundles
                        reactorBundle("org.sodeac.eventdispatcher.api", sodeacVersion).start(),
                        reactorBundle("org.sodeac.eventdispatcher.provider", sodeacVersion).start(),
                        reactorBundle("org.sodeac.eventdispatcher.extension.jmx", sodeacVersion).start(),
                        reactorBundle("org.sodeac.eventdispatcher.common", sodeacVersion).start(),
                        reactorBundle("org.sodeac.eventdispatcher.itest.components", sodeacVersion).start()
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

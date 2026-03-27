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
package org.sodeac.eventdispatcher.itest.runner.providertests;

import static org.junit.Assert.*;

import java.util.Dictionary;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Map;
import java.util.SortedMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import org.junit.Before;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;
import org.ops4j.pax.exam.Configuration;
import org.ops4j.pax.exam.Option;
import org.ops4j.pax.exam.junit.PaxExam;
import org.ops4j.pax.exam.spi.reactors.ExamReactorStrategy;
import org.ops4j.pax.exam.spi.reactors.PerSuite;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.framework.ServiceRegistration;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;
import org.sodeac.eventdispatcher.api.EventDispatcherConstants;
import org.sodeac.eventdispatcher.api.IEventDispatcher;
import org.sodeac.eventdispatcher.api.IMetrics;
import org.sodeac.eventdispatcher.api.IQueueController;
import org.sodeac.eventdispatcher.itest.components.MetricInstances;
import org.sodeac.eventdispatcher.itest.components.base.BaseTestController;
import org.sodeac.eventdispatcher.itest.components.metrics.JobDisableMetricTestController1;
import org.sodeac.eventdispatcher.itest.components.metrics.JobMetricTestController;
import org.sodeac.eventdispatcher.itest.runner.AbstractTest;
import org.sodeac.eventdispatcher.itest.runner.MetricFilterByName;

import com.codahale.metrics.Counter;
import com.codahale.metrics.Gauge;
import com.codahale.metrics.Meter;
import com.codahale.metrics.MetricRegistry;
import com.codahale.metrics.Snapshot;
import com.codahale.metrics.Timer;

@RunWith(PaxExam.class)
@ExamReactorStrategy(PerSuite.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
//@Ignore
public class MetricTest extends AbstractTest
{
    @Inject
    private BundleContext bundleContext;

    @Inject
    private IEventDispatcher eventDispatcher;

    @Inject
    private EventAdmin eventAdmin;

    @Inject
    private MetricInstances metricInstances;

    @Override @Inject

    @Configuration
    public Option[] config()
    {
        return super.config();
    }

    @Before
    public void setUp() { }

    @Test
    public void test00ComponentInstance()
    {
        super.waitQueueIsUp(this.eventDispatcher, BaseTestController.QUEUE_ID, 3000);
        assertNotNull("bundleContext should not be null", this.bundleContext);
        System.out.println("\n\n");
        final Bundle[] bundles = this.bundleContext.getBundles();
        for (final Bundle bundle : bundles)
        {
            System.out.println("[INFO]\t\tbundle " + bundle + ": " + bundle.getHeaders().get(Constants.BUNDLE_VERSION) + " " + getBundleStateName(bundle.getState()));
        }
        System.out.println("\n");

        assertNotNull("EventAdmin should not be null", this.eventAdmin);
        assertNotNull("eventDispatcher should not be null", this.eventDispatcher);
    }

    @Test
    public void test01EventControllerCounter()
    {
        assertNotNull("metricInstances should not be null", this.metricInstances);
        final MetricRegistry metricRegistry = this.metricInstances.getMetricRegistry();
        assertNotNull("metricRegistry should not be null", metricRegistry);

        final SortedMap<String, Counter> countersControllerRegistration = metricRegistry.getCounters
                                                                                                (
                                                                                                        new MetricFilterByName(IMetrics.metricName("default", null, null, IMetrics.POSTFIX_COUNTER, IMetrics.METRICS_EVENT_CONTROLLER)
                                                                                                        ));
        final Counter counterControllerRegistration = countersControllerRegistration.get(countersControllerRegistration.firstKey());
        assertNotNull("counterControllerRegistration should not be null", counterControllerRegistration);

        final long counterBefore = counterControllerRegistration.getCount();
        assertNotEquals("controllerlist should not be empty, because auf component regs", 0L, counterControllerRegistration.getCount());

        // register new controller

        final Dictionary<String, Object> properties = new Hashtable<String, Object>();
        properties.put(EventDispatcherConstants.PROPERTY_QUEUE_ID, "test123");
        final ServiceRegistration<IQueueController> reg = this.bundleContext.registerService(IQueueController.class, new IQueueController() { }, properties);

        final long counterWhile = counterControllerRegistration.getCount();
        assertEquals("size of controllerlist should increment after add registration", counterBefore + 1, counterWhile);

        // unregister controller

        reg.unregister();

        final long counterAfter = counterControllerRegistration.getCount();
        assertEquals("sizeof controllerlist should decrement after remove registration", counterWhile - 1, counterAfter);

    }

    @Test
    public void test02QueueCounter()
    {
        assertNotNull("metricInstances should not be null", this.metricInstances);
        final MetricRegistry metricRegistry = this.metricInstances.getMetricRegistry();
        assertNotNull("metricRegistry should not be null", metricRegistry);

        final SortedMap<String, Counter> countersQueues = metricRegistry.getCounters
                                                                                (
                                                                                        new MetricFilterByName(IMetrics.metricName("default", null, null, IMetrics.POSTFIX_COUNTER, IMetrics.METRICS_QUEUE)
                                                                                        ));
        final Counter counterQueues = countersQueues.get(countersQueues.firstKey());
        assertNotNull("counterQueues should not be null", counterQueues);

        final long counterBefore = counterQueues.getCount();
        assertNotEquals("queuelist should not be empty, because auf component regs", 0L, counterQueues.getCount());

        // register new controller

        final Dictionary<String, Object> properties = new Hashtable<String, Object>();
        properties.put(EventDispatcherConstants.PROPERTY_QUEUE_ID, "test123");
        final ServiceRegistration<IQueueController> reg = this.bundleContext.registerService(IQueueController.class, new IQueueController() { }, properties);

        final long counterWhile = counterQueues.getCount();
        assertEquals("size of queuelist size should increment after add registration", counterBefore + 1, counterWhile);

        // unregister controller

        reg.unregister();

        final long counterAfter = counterQueues.getCount();
        assertEquals("size of  queuelist size should decrement after remove registration", counterWhile - 1, counterAfter);

    }

    @SuppressWarnings("unchecked")
    @Test
    public void test03JobMetrics()
    {
        assertNotNull("metricInstances should not be null", this.metricInstances);
        final MetricRegistry metricRegistry = this.metricInstances.getMetricRegistry();
        assertNotNull("metricRegistry should not be null", metricRegistry);

        final CountDownLatch latch = new CountDownLatch(1);

        final int repeat = 21;
        final int sleeptime = 800;
        final int worktime = 200;
        final String jobId = "job" + repeat + "_" + sleeptime + "_" + worktime;
        final int tolerance = 50 + (30 * repeat);

        String key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_LAST_SEND_EVENT);
        final Gauge<Long> queueLastSendEventGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNotNull("queueLastSendEventGauge should not be null", queueLastSendEventGauge);
        assertNull("queueLastSendEventGauge should be NULL ", queueLastSendEventGauge.getValue());

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_LAST_POST_EVENT);
        final Gauge<Long> queueLastPostEventGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNotNull("queueLastPostEventGauge should not be null", queueLastPostEventGauge);
        assertNull("queueLastPostEventGauge should be NULL ", queueLastPostEventGauge.getValue());

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_SCHEDULE_EVENT);
        final long scheduleCountBefore = metricRegistry.meter(key).getCount();

        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(JobMetricTestController.EVENT_PROPERTY_LATCH, latch);
        eventProperties.put(JobMetricTestController.EVENT_PROPERTY_JOB_ID, jobId);
        eventProperties.put(JobMetricTestController.EVENT_PROPERTY_REPEAT, repeat);
        eventProperties.put(JobMetricTestController.EVENT_PROPERTY_SLEEP_TIME, sleeptime);
        eventProperties.put(JobMetricTestController.EVENT_PROPERTY_WORK_TIME, worktime);
        final Event event = new Event(JobMetricTestController.RUN_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);

        final long startTS = System.currentTimeMillis();

        try
        {
            latch.await(108, TimeUnit.SECONDS);
        }
        catch (final Exception e) { }

        final long stopTS = System.currentTimeMillis();

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_SCHEDULE_EVENT);
        final long scheduleCountAfter = metricRegistry.meter(key).getCount();

        assertEquals("scheduled events should be 1", 1, scheduleCountAfter - scheduleCountBefore);

        // Job Created

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_CREATED);
        final Gauge<Long> jobCreatedGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNotNull("jobCreatedGauge should not be null", jobCreatedGauge);
        long diff = jobCreatedGauge.getValue() - startTS;
        assertTrue("diff job-created-gauge should be 0 (+/- 50): " + diff, super.checkTimeMeasure(0, diff, 50, -1));

        // Job Started

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_STARTED);
        final Gauge<Long> jobStartedGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNotNull("jobStartedGauge should not be null", jobStartedGauge);
        diff = jobStartedGauge.getValue() - (startTS + ((repeat - 1) * sleeptime) + ((repeat - 1) * worktime));
        assertTrue("diff job-started-gauge should be 0 (+/- " + tolerance + "): " + diff, super.checkTimeMeasure(0, diff, tolerance, -1));

        // Last Heartbeat

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_LAST_HEARTBEAT);
        final Gauge<Long> jobLastHeartbeatGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNotNull("jobLastHeartbeatGauge should not be null", jobLastHeartbeatGauge);
        diff = jobLastHeartbeatGauge.getValue() - (startTS + ((repeat - 1) * sleeptime) + ((repeat - 1) * worktime));
        assertTrue("diff job-lastheartbeat-gauge should be 0 (+/- " + tolerance + "): " + diff, super.checkTimeMeasure(0, diff, tolerance, -1));

        // Last SendEvent

        diff = queueLastSendEventGauge.getValue() - stopTS;
        assertTrue("diff queue-lastsendevent-gauge should be 0 (+/- " + tolerance + "): " + diff, super.checkTimeMeasure(0, diff, tolerance, -1));

        // Last PostEvent

        diff = queueLastPostEventGauge.getValue() - stopTS;
        assertTrue("diff queue-lastpostevent-gauge should be 0 (+/- " + tolerance + "): " + diff, super.checkTimeMeasure(0, diff, tolerance, -1));

        // Job Finished

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_FINISHED);
        final Gauge<Long> jobFinishedGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNotNull("jobFinishedGauge should not be null", jobFinishedGauge);
        diff = jobFinishedGauge.getValue() - stopTS;
        assertTrue("diff job-finished-gauge should be 0 (+/- 50) ", super.checkTimeMeasure(0, diff, 50, -1));

        // Counter/Meter/Timer Run Job

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, jobId, IMetrics.POSTFIX_TIMER, IMetrics.METRICS_RUN_TASK);
        final Timer runMeter = metricRegistry.getTimers(new MetricFilterByName(key)).get(key);
        assertNotNull("jobRunTimer should not be null", runMeter);
        assertEquals("jobRunTimer.count should equals repeat", repeat, (int) runMeter.getCount());

        assertTrue("statistic runtime. (event / second) should be 1.0 (+/- 0.3): " + runMeter.getMeanRate(), super.checkMetric(1.0, runMeter.getMeanRate(), 0.3, -1));
        final Snapshot sn = runMeter.getSnapshot();
        final double runtimeAVG = sn.getMedian() / 1000000.0;
        assertTrue("runtime.avg should equals 200 (+/- 20) " + runtimeAVG, super.checkMetric(200.0, runtimeAVG, 20, -1));

        // Counter/Meter SendEvent

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_TIMER, IMetrics.METRICS_SEND_EVENT);
        final Timer sendEventMeter = metricRegistry.getTimers(new MetricFilterByName(key)).get(key);
        assertNotNull("sendEventMeter should not be null", sendEventMeter);
        assertEquals("sendEventMeter.count should equals repeat", repeat, (int) sendEventMeter.getCount());

        assertTrue("statistic sendEvent (event / second) should be 1.0 (+/- 0.3): " + sendEventMeter.getMeanRate(), super.checkMetric(1.0, sendEventMeter.getMeanRate(), 0.3, -1));

        // Counter/Meter SendEvent

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_POST_EVENT);
        final Meter postEventMeter = metricRegistry.getMeters(new MetricFilterByName(key)).get(key);
        assertNotNull("postEventMeter should not be null", postEventMeter);
        assertEquals("postEventMeter.count should equals repeat", repeat, (int) postEventMeter.getCount());

        assertTrue("statistic postEvent (event / second) should be 1.0 (+/- 0.3): " + postEventMeter.getMeanRate(), super.checkMetric(1.0, postEventMeter.getMeanRate(), 0.3, -1));

        // Counter/Meter Signal

        key = IMetrics.metricName("default", JobMetricTestController.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_SIGNAL);
        final Meter signalMeter = metricRegistry.getMeters(new MetricFilterByName(key)).get(key);
        assertNotNull("signalMeter should not be null", signalMeter);
        assertEquals("signalMeter.count should equals repeat", repeat, (int) signalMeter.getCount());

        assertTrue("statistic signal (event / second) should be 1.0 (+/- 0.3): " + signalMeter.getMeanRate(), super.checkMetric(1.0, signalMeter.getMeanRate(), 0.3, -1));

    }

    @SuppressWarnings("unchecked")
    @Test
    public void test04DisableJobMetrics1()
    {
        assertNotNull("metricInstances should not be null", this.metricInstances);
        final MetricRegistry metricRegistry = this.metricInstances.getMetricRegistry();
        assertNotNull("metricRegistry should not be null", metricRegistry);

        final CountDownLatch latch = new CountDownLatch(1);

        final int repeat = 3;
        final int sleeptime = 100;
        final int worktime = 500;
        final String jobId = "job1" + repeat + "_" + sleeptime + "_" + worktime;

        String key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_LAST_SEND_EVENT);
        final Gauge<Long> queueLastSendEventGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNull("queueLastSendEventGauge  of disabled metric should not be null", queueLastSendEventGauge);

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_LAST_POST_EVENT);
        final Gauge<Long> queueLastPostEventGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNull("queueLastPostEventGauge of disabled metric should be null", queueLastPostEventGauge);

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_SCHEDULE_EVENT);
        final Meter scheduleCountBeforeMeter = metricRegistry.getMeters(new MetricFilterByName(key)).get(key);
        assertNull("scheduleCountBeforeMeter of disabled metric should be null", scheduleCountBeforeMeter);

        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(JobDisableMetricTestController1.EVENT_PROPERTY_LATCH, latch);
        eventProperties.put(JobDisableMetricTestController1.EVENT_PROPERTY_JOB_ID, jobId);
        eventProperties.put(JobDisableMetricTestController1.EVENT_PROPERTY_REPEAT, repeat);
        eventProperties.put(JobDisableMetricTestController1.EVENT_PROPERTY_SLEEP_TIME, sleeptime);
        eventProperties.put(JobDisableMetricTestController1.EVENT_PROPERTY_WORK_TIME, worktime);
        final Event event = new Event(JobDisableMetricTestController1.RUN_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);

        try
        {
            latch.await(108, TimeUnit.SECONDS);
        }
        catch (final Exception e) { }

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_SCHEDULE_EVENT);
        final Meter scheduleCountAfterMeter = metricRegistry.getMeters(new MetricFilterByName(key)).get(key);
        assertNull("scheduleCountAfterMeter of disabled metric should be null", scheduleCountAfterMeter);

        // Job Created

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_CREATED);
        final Gauge<Long> jobCreatedGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNull("jobCreatedGauge of disabled metric should be null", jobCreatedGauge);

        // Job Started

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_STARTED);
        final Gauge<Long> jobStartedGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNull("jobStartedGauge of disabled metric should be null", jobStartedGauge);

        // Last Heartbeat

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_LAST_HEARTBEAT);
        final Gauge<Long> jobLastHeartbeatGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNull("jobLastHeartbeatGauge of disabled metric should be null", jobLastHeartbeatGauge);

        // Job Finished

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, jobId, IMetrics.POSTFIX_GAUGE, IMetrics.GAUGE_TASK_FINISHED);
        final Gauge<Long> jobFinishedGauge = metricRegistry.getGauges(new MetricFilterByName(key)).get(key);
        assertNull("jobFinishedGauge of disabled metric should be null", jobFinishedGauge);

        // Counter/Meter/Timer Run Job

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, jobId, IMetrics.POSTFIX_TIMER, IMetrics.METRICS_RUN_TASK);
        final Timer runMeter = metricRegistry.getTimers(new MetricFilterByName(key)).get(key);
        assertNull("disabled jobRunTimer should be null", runMeter);

        // Counter/Meter SendEvent

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_TIMER, IMetrics.METRICS_SEND_EVENT);
        final Timer sendEventMeter = metricRegistry.getTimers(new MetricFilterByName(key)).get(key);
        assertNull("sendEventMeter should be null", sendEventMeter);

        // Counter/Meter SendEvent

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_POST_EVENT);
        final Meter postEventMeter = metricRegistry.getMeters(new MetricFilterByName(key)).get(key);
        assertNull("postEventMeter should be null", postEventMeter);

        // Counter/Meter Signal

        key = IMetrics.metricName("default", JobDisableMetricTestController1.QUEUE_ID, null, IMetrics.POSTFIX_METER, IMetrics.METRICS_SIGNAL);
        final Meter signalMeter = metricRegistry.getMeters(new MetricFilterByName(key)).get(key);
        assertNull("signalMeter should be null", signalMeter);

    }

}

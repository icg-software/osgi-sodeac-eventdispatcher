/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.runner.providertests;

import static org.junit.Assert.*;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import org.junit.Before;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;
import org.ops4j.pax.exam.Configuration;
import org.ops4j.pax.exam.Option;
import org.ops4j.pax.exam.cm.ConfigurationAdminOptions;
import org.ops4j.pax.exam.cm.ConfigurationOption;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.framework.InvalidSyntaxException;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;
import org.sodeac.eventdispatcher.api.IEventDispatcher;
import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.IQueuedEvent;
import org.sodeac.eventdispatcher.itest.components.TracingEvent;
import org.sodeac.eventdispatcher.itest.components.TracingObject;
import org.sodeac.eventdispatcher.itest.components.base.BaseDelayedTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseEventRegistrationTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseExceptionTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseFilterTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseGetJobTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseHeartBeatTimeOutJob;
import org.sodeac.eventdispatcher.itest.components.base.BaseHeartbeatTimeoutTestController;
import org.sodeac.eventdispatcher.itest.components.base.BasePeriodicJobTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseReCreateWorkerTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseReScheduleTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseServiceTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseTestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseTestScheduleEventList;
import org.sodeac.eventdispatcher.itest.components.base.BaseTestTypeMatchingController;
import org.sodeac.eventdispatcher.itest.components.base.BaseTimeoutAndStop1TestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseTimeoutAndStop2TestController;
import org.sodeac.eventdispatcher.itest.components.base.BaseTimeoutTestController;
import org.sodeac.eventdispatcher.itest.runner.AbstractIT;

@FixMethodOrder(MethodSorters.NAME_ASCENDING)
// @Ignore
public class BaseContainerIT extends AbstractIT
{
    @Inject
    private BundleContext bundleContext;
    
    @Inject
    private IEventDispatcher eventDispatcher;
    
    @Inject
    private EventAdmin eventAdmin;
    
    @Configuration
    public static Option[] config() throws IOException
    {
        final Option[] optionsSuper = AbstractIT.config();
        final Option[] options = new Option[optionsSuper.length + 1];
        
        System.arraycopy(optionsSuper, 0, options, 0, optionsSuper.length);
        
        final ConfigurationOption configProps = ConfigurationAdminOptions.newConfiguration("org.sodeac.eventdispatcher.common.controller.queuefactory");
        configProps.put("queueid", BaseTestTypeMatchingController.QUEUE_ID);
        configProps.put("queuetype", BaseTestTypeMatchingController.QUEUE_TYPE);
        options[optionsSuper.length] = configProps.asOption();
        
        return options;
    }
    
    @Before
    public void setUp()
    { }
    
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
    
    @Test(timeout = 5000)
    public void test01SimplestDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 4. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
    }
    
    @Test(timeout = 20000)
    public void test02ScheduleEventListDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseTestScheduleEventList.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseTestScheduleEventList.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseTestScheduleEventList.BUSY_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            Thread.sleep(BaseTestScheduleEventList.BUSY_TIME / 2);
        }
        catch (final Exception e)
        {
            e.printStackTrace();
        }
        
        this.eventAdmin.sendEvent(new Event(BaseTestScheduleEventList.SCHEDULE_EVENT, eventProperties));
        this.eventAdmin.sendEvent(new Event(BaseTestScheduleEventList.SCHEDULE_EVENT, eventProperties));
        this.eventAdmin.sendEvent(new Event(BaseTestScheduleEventList.SCHEDULE_EVENT, eventProperties));
        
        try
        {
            Thread.sleep(BaseTestScheduleEventList.BUSY_TIME);
        }
        catch (final Exception e)
        {
            e.printStackTrace();
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 4. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        assertEquals("signal should be correct", BaseTestScheduleEventList.SIGNAL_EVENT_SIZE + 3, tracingObject.getTracingEventList().get(tracingEventPosition).getSignal());
        tracingEventPosition++;
        
    }
    
    @Test(timeout = 5000 + BaseDelayedTestController.DELAY)
    public void test03SimpleDelayedDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseDelayedTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseDelayedTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseDelayedTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5 + (BaseDelayedTestController.DELAY / 1000), TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long fireEventTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 4. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        final long timeDiff = fireEventTimeStamp - schedulingTimeStamp;
        assertTrue("Time between Scheduling Event and Refire Event should be  " + BaseDelayedTestController.DELAY + " (+/- 50 ms). Actual: " + timeDiff, super.checkTimeMeasure(BaseDelayedTestController.DELAY, timeDiff, 50, -1));
        
        System.out.println("[INFO] Definied delay for simpleDelayTest: " + BaseDelayedTestController.DELAY + " ms / measured delay on runtime: " + timeDiff + " ms");
    }
    
    @Test(timeout = 5000 + BaseTimeoutTestController.SLEEP_VALUE)
    public void test04SimpleTimeoutDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseTimeoutTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseTimeoutTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseTimeoutTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5 + (BaseTimeoutTestController.SLEEP_VALUE / 1000), TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Job TimeOut
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job TimeOut", TracingEvent.ON_JOB_TIMEOUT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long timeoutTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        assertTrue("Timeout Handling should be invoked after  " + BaseTimeoutTestController.TIMEOUT_VALUE + " (+/- 100 ms). Actual: " + (timeoutTimeStamp - schedulingTimeStamp),
                   super.checkTimeMeasure(BaseTimeoutTestController.TIMEOUT_VALUE, timeoutTimeStamp - schedulingTimeStamp, 100, -1)
        );
        System.out.println("[INFO] Definied timeout for timeoutTest: " + BaseTimeoutTestController.TIMEOUT_VALUE + " ms / measured timeouthandling on runtime: " + (timeoutTimeStamp - schedulingTimeStamp) + " ms");
        
    }
    
    @Test(timeout = 7000 + BaseTimeoutAndStop1TestController.SLEEP_VALUE)
    public void test05TimeoutWithStopDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseTimeoutAndStop1TestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseTimeoutAndStop1TestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseTimeoutAndStop1TestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5 + (BaseTimeoutAndStop1TestController.SLEEP_VALUE / 1000), TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        try
        {
            Thread.sleep(2000);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Job TimeOut
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job TimeOut", TracingEvent.ON_JOB_TIMEOUT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long timeoutTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 4. Signal Interrupt
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final String signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Expect Event scheduled", "INTERRUPT", signal);
        tracingEventPosition++;
        
        assertFalse("tracingEventLists should contains no more items " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        
        assertTrue("Timeout Handling should be invoked after  " + BaseTimeoutAndStop1TestController.TIMEOUT_VALUE + " (+/- 100 ms). Actual: " + (timeoutTimeStamp - schedulingTimeStamp),
                   super.checkTimeMeasure(BaseTimeoutAndStop1TestController.TIMEOUT_VALUE, timeoutTimeStamp - schedulingTimeStamp, 100, -1)
        );
        System.out.println("[INFO] Definied timeout for timeoutAndStop1Test: " + BaseTimeoutAndStop1TestController.TIMEOUT_VALUE + " ms / measured timeouthandling on runtime: " + (timeoutTimeStamp - schedulingTimeStamp) + " ms");
        
    }
    
    @Test(timeout = 7000 + BaseTimeoutAndStop2TestController.SLEEP_VALUE)
    public void test06TimeoutTimeoutWithStopAndMoreLifetimeDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseTimeoutAndStop2TestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseTimeoutAndStop2TestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseTimeoutAndStop2TestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5 + (BaseTimeoutAndStop2TestController.SLEEP_VALUE / 1000), TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        try
        {
            Thread.sleep(2000);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Job TimeOut
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job TimeOut", TracingEvent.ON_JOB_TIMEOUT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long timeoutTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 4. Signal More Time 0
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        String signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Expect Event scheduled", "MORE_LIFE_TIME_0", signal);
        tracingEventPosition++;
        
        // 5. Signal More Time 0
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Expect Event scheduled", "MORE_LIFE_TIME_1", signal);
        tracingEventPosition++;
        
        // 6. Signal More Time 0
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Expect Event scheduled", "MORE_LIFE_TIME_2", signal);
        tracingEventPosition++;
        
        // 7. Signal Interrupt
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Expect Event scheduled", "INTERRUPT", signal);
        tracingEventPosition++;
        
        assertFalse("tracingEventLists should contains no more items " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        
        assertTrue("Timeout Handling should be invoked after  " + BaseTimeoutAndStop2TestController.TIMEOUT_VALUE + " (+/- 100 ms). Actual: " + (timeoutTimeStamp - schedulingTimeStamp),
                   super.checkTimeMeasure(BaseTimeoutAndStop2TestController.TIMEOUT_VALUE, timeoutTimeStamp - schedulingTimeStamp, 100, -1)
        );
        System.out.println("[INFO] Definied timeout for timeoutAndStop2Test: " + BaseTimeoutAndStop2TestController.TIMEOUT_VALUE + " ms / measured timeouthandling on runtime: " + (timeoutTimeStamp - schedulingTimeStamp) + " ms");
        
    }
    
    @Test(timeout = 60000)
    public void test07SimpleHearbeatTimeoutDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseHeartbeatTimeoutTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseHeartbeatTimeoutTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseHeartbeatTimeoutTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(20, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Job TimeOut
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job TimeOut", TracingEvent.ON_JOB_TIMEOUT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long timeoutTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        final long idealValue = BaseHeartbeatTimeoutTestController.HEARTBEAT_TIMEOUT + BaseHeartBeatTimeOutJob.HEARTBEATS_IN_TIME;
        final long timeDiff = timeoutTimeStamp - schedulingTimeStamp;
        
        assertTrue("HeartbeitTimeout Handling should be invoked after  " + idealValue + " (+/- 100 ms). Actual: " + timeDiff, super.checkTimeMeasure(idealValue, timeDiff, 100, -1));
        System.out.println("[INFO] Definied heartbeattimeout for target timeoutDelayTest: " + idealValue + " ms / measured timeouthandling on runtime: " + timeDiff + " ms");
        
    }
    
    @Test(timeout = 25000)
    public void test08RecreateWorkerDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseReCreateWorkerTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        CountDownLatch latch = new CountDownLatch(1);
        
        Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseReCreateWorkerTestController.EVENT_PROPERTY_LATCH, latch);
        eventProperties.put(BaseReCreateWorkerTestController.EVENT_PROPERTY_SIGNAL, "FIRST_WORKER");
        Event event = new Event(BaseReCreateWorkerTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            Thread.sleep(BaseReCreateWorkerTestController.TIMEOUT_VALUE + 1500);
        }
        catch (final Exception e)
        {
        }
        
        latch = new CountDownLatch(1);
        
        eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseReCreateWorkerTestController.EVENT_PROPERTY_LATCH, latch);
        eventProperties.put(BaseReCreateWorkerTestController.EVENT_PROPERTY_SIGNAL, "SECOND_WORKER");
        event = new Event(BaseReCreateWorkerTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            Thread.sleep(BaseReCreateWorkerTestController.SLEEP_VALUE + 3000);
        }
        catch (final Exception e)
        {
            e.printStackTrace();
        }
        
        String signal = null;
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule First Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. 5 Signals until Timeout (5400 ms)
        
        for (int i = 0; i < 5; i++)
        {
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
            assertEquals("Expect Event scheduled", "FIRST_WORKER_false", signal);
            tracingEventPosition++;
        }
        
        // 4. First Job TimeOut
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job TimeOut", TracingEvent.ON_JOB_TIMEOUT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        long timeoutTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        long timeDiff = timeoutTimeStamp - schedulingTimeStamp;
        
        assertTrue("First jobtimeout on recreate test  should be " + BaseReCreateWorkerTestController.TIMEOUT_VALUE + " (+/- 100 ms). Actual: " + timeDiff,
                   super.checkTimeMeasure(BaseReCreateWorkerTestController.TIMEOUT_VALUE, timeDiff, 100, -1)
        );
        System.out.println("[INFO] Definied first jobtimeout in worker-recreate test: " + BaseReCreateWorkerTestController.TIMEOUT_VALUE + " ms / measured timeouthandling on runtime: " + timeDiff + " ms");
        
        // 5. First Job continue working with timeout flag = true // + 6000
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Expect Event scheduled", "FIRST_WORKER_true", signal);
        tracingEventPosition++;
        
        // 6. Schedule Second Event // +6900
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 7. 2 x 5 Signals until second timeout
        
        for (int i = 0; i < 5; i++)
        {
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
            assertEquals("Expect Event scheduled", "FIRST_WORKER_true", signal);
            tracingEventPosition++;
            
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
            assertEquals("Expect Event scheduled", "SECOND_WORKER_false", signal);
            tracingEventPosition++;
        }
        
        // 4. First Job TimeOut
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job TimeOut", TracingEvent.ON_JOB_TIMEOUT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        timeoutTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        timeDiff = timeoutTimeStamp - schedulingTimeStamp;
        assertTrue("Second jobtimeout on recreate test  should be " + BaseReCreateWorkerTestController.TIMEOUT_VALUE + " (+/- 100 ms). Actual: " + timeDiff,
                   super.checkTimeMeasure(BaseReCreateWorkerTestController.TIMEOUT_VALUE, timeDiff, 100, -1)
        );
        System.out.println("[INFO] Definied second jobtimeout with new worker in worker-recreate test: " + BaseReCreateWorkerTestController.TIMEOUT_VALUE + " ms / measured timeouthandling on runtime: " + timeDiff + " ms");
        
        for (int i = 0; i < 6; i++)
        {
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
            assertEquals("Expect Event scheduled", "SECOND_WORKER_true", signal);
            tracingEventPosition++;
        }
        
    }
    
    @Test(timeout = 5000)
    public void test09SimpleExceptionDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseExceptionTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseExceptionTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseExceptionTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Error
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Error", TracingEvent.ON_JOB_ERROR, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
    }
    
    @Test(timeout = 12000)
    public void test10SimpleReScheduleDispatcherWorkflow1()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseReScheduleTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseReScheduleTestController.EVENT_PROPERTY_LATCH, latch);
        Event event = new Event(BaseReScheduleTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            Thread.sleep(BaseReScheduleTestController.RESCHEDULE_DELAY);
        }
        catch (final Exception e)
        {
        }
        
        event = new Event(BaseReScheduleTestController.RESCHEDULE_EVENT1, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5 + (BaseReScheduleTestController.DELAY / 1000), TimeUnit.SECONDS); // TODO Timeout??
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long fireEventTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 4. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        final long idealTimeDiff = BaseReScheduleTestController.DELAY + BaseReScheduleTestController.RESCHEDULE_DELAY;
        final long timeDiff = fireEventTimeStamp - schedulingTimeStamp;
        assertTrue("Time between Scheduling Event and Refire Event after rescheduling1 should be >= " + idealTimeDiff + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(idealTimeDiff, timeDiff, 150, -1));
        System.out.println("[INFO] Definied delay for reschedulingDelayTest1: " + idealTimeDiff + " ms / measured delay on runtime: " + (fireEventTimeStamp - schedulingTimeStamp) + " ms");
        
        // Clear Tracing for Reschedule 2 Test
        final TracingEvent queueObserve = tracingObject.getTracingEventList().get(0);
        tracingObject.getTracingEventList().clear();
        tracingObject.getTracingEventList().add(queueObserve);
    }
    
    @Test(timeout = 10000)
    public void test11SimpleReScheduleDispatcherWorkflow2()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseReScheduleTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseReScheduleTestController.EVENT_PROPERTY_LATCH, latch);
        Event event = new Event(BaseReScheduleTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            Thread.sleep(BaseReScheduleTestController.RESCHEDULE_DELAY);
        }
        catch (final Exception e)
        {
        }
        
        event = new Event(BaseReScheduleTestController.RESCHEDULE_EVENT2, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long schedulingTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 3. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        final long fireEventTimeStamp = tracingObject.getTracingEventList().get(tracingEventPosition).getTimestamp();
        tracingEventPosition++;
        
        // 4. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        final long idealTimeDiff = BaseReScheduleTestController.RESCHEDULE_DELAY;
        final long timeDiff = fireEventTimeStamp - schedulingTimeStamp;
        assertTrue("Time between Scheduling Event and Refire Event after rescheduling2 should be >= " + idealTimeDiff + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(idealTimeDiff, timeDiff, 150, -1));
        System.out.println("[INFO] Definied delay for reschedulingDelayTest2: " + idealTimeDiff + " ms / measured delay on runtime: " + (fireEventTimeStamp - schedulingTimeStamp) + " ms");
    }
    
    @Test(timeout = 12000)
    public void test12GetJobDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseGetJobTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseGetJobTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseGetJobTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            Thread.sleep(1000);
        }
        catch (final Exception e)
        {
        }
        
        this.eventAdmin.sendEvent(new Event(BaseGetJobTestController.GETJOB_EVENT, new HashMap<String, Object>()));
        
        try
        {
            latch.await(5 + (BaseGetJobTestController.DELAY / 1000), TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Signal 1 Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        String signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("First signal should be \"JOB_FOUND\"", "JOB_FOUND", signal);
        tracingEventPosition++;
        
        // 4. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 7. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        this.eventAdmin.sendEvent(new Event(BaseGetJobTestController.GETJOB_EVENT, new HashMap<String, Object>()));
        
        try
        {
            Thread.sleep(3000);
        }
        catch (final Exception e)
        {
        }
        
        // 8. Signal 2 Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        signal = tracingObject.getTracingEventList().get(tracingEventPosition).getSignal();
        assertEquals("Second signal should be \"JOB_NOT_FOUND\"", "JOB_NOT_FOUND", signal);
        tracingEventPosition++;
    }
    
    @Test(timeout = 10000)
    public void test13PropertyBlockDispatcherWorkflow()
    {
        final IPropertyBlock propertyBlock = this.eventDispatcher.createPropertyBlock();
        
        assertEquals("size of propertyBlockItems should be empty", 0, propertyBlock.getProperties().size());
        assertEquals("size of propertyBlockItems should be empty", 0, propertyBlock.getPropertyKeySet().size());
        
        propertyBlock.setProperty("key1", "value1");
        propertyBlock.setProperty("key2", "value2");
        
        assertEquals("size of propertyBlockItems should have correct size", 2, propertyBlock.getProperties().size());
        assertEquals("size of propertyBlockItemsKeys should have correct size", 2, propertyBlock.getPropertyKeySet().size());
        
        boolean foundKey1 = false;
        boolean foundKey2 = false;
        
        for (final String key : propertyBlock.getPropertyKeySet())
        {
            if (key.equals("key1"))
            {
                assertFalse("key should be found only one time", foundKey1);
                foundKey1 = true;
            }
            if (key.equals("key2"))
            {
                assertFalse("key should be found only one time", foundKey2);
                foundKey2 = true;
            }
        }
        
        assertTrue("both keys should be found", foundKey1 && foundKey2);
        
        assertEquals("value should be correct", "value1", propertyBlock.getProperty("key1"));
        assertEquals("value should be correct", "value2", propertyBlock.getProperty("key2"));
        
        propertyBlock.removeProperty("key1");
        
        assertEquals("size of propertyBlockItems should have correct size", 1, propertyBlock.getProperties().size());
        assertEquals("size of propertyBlockItemsKeys should have correct size", 1, propertyBlock.getPropertyKeySet().size());
        
        foundKey2 = false;
        
        for (final String key : propertyBlock.getPropertyKeySet())
        {
            assertNotEquals("key1 should not be found", "key1", key);
            if (key.equals("key2"))
            {
                assertFalse("key should be found only one time", foundKey2);
                foundKey2 = true;
            }
        }
        
        assertTrue("key should be found", foundKey2);
        
        assertNull("value should be correct", propertyBlock.getProperty("key1"));
        assertEquals("value should be correct", "value2", propertyBlock.getProperty("key2"));
        
        propertyBlock.clear();
        
        assertEquals("size of propertyBlockItems should have correct size", 0, propertyBlock.getProperties().size());
        assertEquals("size of propertyBlockItemsKeys should have correct size", 0, propertyBlock.getPropertyKeySet().size());
        
        for (final String key : propertyBlock.getPropertyKeySet())
        {
            assertNotEquals("key1 should not be found", "key1", key);
            assertNotEquals("key2 should not be found", "key2", key);
        }
        
        assertNull("value should be correct", propertyBlock.getProperty("key1"));
        assertNull("value should be correct", propertyBlock.getProperty("key2"));
        
    }
    
    @Test(timeout = 13000)
    public void test14FilterDispatcherWorkflow() throws InvalidSyntaxException
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseFilterTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        final CountDownLatch latch = new CountDownLatch(1);
        
        final String keyEventTopic = "EVENT_TOPIC";
        
        final String stringValue1 = "STRVAL1";
        final String stringValue2 = "STRVAL2";
        final String stringValue3 = "STRVAL3";
        
        final String intValue1 = "INTVAL1";
        final String intValue2 = "INTVAL2";
        final String intValue3 = "INTVAL3";
        
        final String boolValue1 = "BOOLVAL1";
        final String boolValue2 = "BOOLVAL2";
        
        final String queueEventPrefix = "Q";
        final String jobPrefex = "J";
        
        Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseFilterTestController.EVENT_PROPERTY_LATCH, latch);
        
        eventProperties.put(keyEventTopic, BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT1);
        eventProperties.put(stringValue1, "value1");
        eventProperties.put(stringValue2, "value2");
        eventProperties.put(stringValue3, "value3");
        eventProperties.put(intValue1, 10);
        eventProperties.put(intValue2, 200);
        eventProperties.put(intValue3, 3000);
        eventProperties.put(boolValue1, true);
        eventProperties.put(boolValue2, false);
        
        Map<String, Object> queuedEventProps = new HashMap<String, Object>();
        for (final Entry<String, Object> entry : eventProperties.entrySet())
        {
            queuedEventProps.put(queueEventPrefix + entry.getKey(), entry.getValue());
        }
        eventProperties.put(BaseFilterTestController.PROPERTY_QE_PROPS, queuedEventProps);
        
        Map<String, Object> jobProps = new HashMap<String, Object>();
        for (final Entry<String, Object> entry : eventProperties.entrySet())
        {
            jobProps.put(jobPrefex + entry.getKey(), entry.getValue());
        }
        eventProperties.put(BaseFilterTestController.PROPERTY_JOB_PROPS, jobProps);
        
        final Event event1 = new Event(BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT1, eventProperties);
        this.eventAdmin.sendEvent(event1);
        
        eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseFilterTestController.EVENT_PROPERTY_LATCH, latch);
        
        eventProperties.put(keyEventTopic, BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT2);
        eventProperties.put(stringValue1, "valuea");
        eventProperties.put(stringValue2, "valueb");
        eventProperties.put(stringValue3, "valuec");
        eventProperties.put(intValue1, -10);
        eventProperties.put(intValue2, -200);
        eventProperties.put(intValue3, -3000);
        eventProperties.put(boolValue1, false);
        eventProperties.put(boolValue2, null);
        
        queuedEventProps = new HashMap<String, Object>();
        for (final Entry<String, Object> entry : eventProperties.entrySet())
        {
            queuedEventProps.put(queueEventPrefix + entry.getKey(), entry.getValue());
        }
        eventProperties.put(BaseFilterTestController.PROPERTY_QE_PROPS, queuedEventProps);
        
        jobProps = new HashMap<String, Object>();
        for (final Entry<String, Object> entry : eventProperties.entrySet())
        {
            jobProps.put(jobPrefex + entry.getKey(), entry.getValue());
        }
        eventProperties.put(BaseFilterTestController.PROPERTY_JOB_PROPS, jobProps);
        
        final Event event2 = new Event(BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT2, eventProperties);
        this.eventAdmin.sendEvent(event2);
        
        eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseFilterTestController.EVENT_PROPERTY_LATCH, latch);
        
        eventProperties.put(keyEventTopic, BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT3);
        eventProperties.put(stringValue1, "abc");
        eventProperties.put(stringValue2, "xyz");
        eventProperties.put(stringValue3, null);
        eventProperties.put(intValue1, 1);
        eventProperties.put(intValue2, 2);
        eventProperties.put(intValue3, 3);
        eventProperties.put(boolValue1, false);
        eventProperties.put(boolValue2, true);
        
        queuedEventProps = new HashMap<String, Object>();
        for (final Entry<String, Object> entry : eventProperties.entrySet())
        {
            queuedEventProps.put(queueEventPrefix + entry.getKey(), entry.getValue());
        }
        eventProperties.put(BaseFilterTestController.PROPERTY_QE_PROPS, queuedEventProps);
        
        jobProps = new HashMap<String, Object>();
        for (final Entry<String, Object> entry : eventProperties.entrySet())
        {
            jobProps.put(jobPrefex + entry.getKey(), entry.getValue());
        }
        eventProperties.put(BaseFilterTestController.PROPERTY_JOB_PROPS, jobProps);
        
        final Event event3 = new Event(BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT3, eventProperties);
        this.eventAdmin.sendEvent(event3);
        
        try
        {
            Thread.sleep(3000);
        }
        catch (final Exception e)
        {
        }
        
        final IQueuedEvent queuedEvent1 = (IQueuedEvent) queue.getStatePropertyBlock().getProperty(BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT1);
        assertNotNull("queuedEvent1  should not be null", queuedEvent1);
        assertEquals("queuedEvent1.event should be event1", event1.getProperty(keyEventTopic), queuedEvent1.getEvent().getProperty(keyEventTopic));
        
        final IQueuedEvent queuedEvent2 = (IQueuedEvent) queue.getStatePropertyBlock().getProperty(BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT2);
        assertNotNull("queuedEvent2  should not be null", queuedEvent2);
        assertEquals("queuedEvent2.event should be event2", event2.getProperty(keyEventTopic), queuedEvent2.getEvent().getProperty(keyEventTopic));
        
        final IQueuedEvent queuedEvent3 = (IQueuedEvent) queue.getStatePropertyBlock().getProperty(BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT3);
        assertNotNull("queuedEvent3  should not be null", queuedEvent3);
        assertEquals("queuedEvent3.event should be event3", event3.getProperty(keyEventTopic), queuedEvent3.getEvent().getProperty(keyEventTopic));
        
        final IQueueTask job1 = (IQueueTask) queuedEvent1.getProperty(BaseFilterTestController.PROPERTY_JOB);
        assertNotNull("job1  should not be null", job1);
        
        final IQueueTask job2 = (IQueueTask) queuedEvent2.getProperty(BaseFilterTestController.PROPERTY_JOB);
        assertNotNull("job2  should not be null", job2);
        
        final IQueueTask job3 = (IQueueTask) queuedEvent3.getProperty(BaseFilterTestController.PROPERTY_JOB);
        assertNotNull("job3  should not be null", job3);
        
        // test queueevent filter
        
        assertTrue("queue.getEventList  1 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QSTRVAL1=value1)"), null)
                   )
        );
        
        // test some filter expressions
        
        assertTrue("queue.getEventList  2 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent2 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QINTVAL2=-200)"), null)
                   )
        );
        assertTrue("queue.getEventList  3 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent2, queuedEvent3 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QINTVAL2>=-300)"), null)
                   )
        );
        assertTrue("queue.getEventList  4 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent3 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QINTVAL2>=0)"), null)
                   )
        );
        assertTrue("queue.getEventList  5 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent2 },
                       queue.getEventList(null, this.bundleContext.createFilter("(!(QINTVAL2>=0))"), null)
                   )
        );
        assertTrue("queue.getEventList  6 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent2, queuedEvent3 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QINTVAL3=*)"), null)
                   )
        );
        assertTrue("queue.getEventList  7 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QSTRVAL1=*ue1)"), null)
                   )
        );
        assertTrue("queue.getEventList  8 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent2 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QSTRVAL1=value*)"), null)
                   )
        );
        assertTrue("queue.getEventList  9 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent2, queuedEvent3 },
                       queue.getEventList(null, this.bundleContext.createFilter("(|(QSTRVAL1=value*)(QSTRVAL1=abc))"), null)
                   )
        );
        assertTrue("queue.getEventList 10 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QBOOLVAL1=true)"), null)
                   )
        );
        assertTrue("queue.getEventList 11 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent2, queuedEvent3 },
                       queue.getEventList(null, this.bundleContext.createFilter("(QBOOLVAL1=false)"), null)
                   )
        );
        assertTrue("queue.getEventList 12 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent2 },
                       queue.getEventList(null, this.bundleContext.createFilter("(!(|(QBOOLVAL2=true)(QBOOLVAL2=false)))"), null)
                   )
        );
        
        // test event filter
        
        assertTrue("queue.getEventList nativ  1 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1 },
                       queue.getEventList(null, null, this.bundleContext.createFilter("(STRVAL1=value1)"))
                   )
        );
        
        // test job filter
        
        assertTrue("queue.getJobList  1 should returns correct list", listContentEqueals(
                       new Object[]
                           { job2 },
                       queue.getTaskList(this.bundleContext.createFilter("(JSTRVAL2=valueb)"))
                   )
        );
        
        // test topic
        
        assertTrue("queue.getEventList topic 1 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent3 },
                       queue.getEventList(new String[]
                                              {
                                                  BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT1,
                                                  BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.EVENT3
                                              }, null, null
                       )
                   )
        );
        
        assertTrue("queue.getEventList topic 2 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent2, queuedEvent3 },
                       queue.getEventList(new String[]
                                              { BaseFilterTestController.ALL }, null, null
                       )
                   )
        );
        assertTrue("queue.getEventList topic 3 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent1, queuedEvent2, queuedEvent3 },
                       queue.getEventList(new String[]
                                              { BaseFilterTestController.SCHEDULE_EVENT + BaseFilterTestController.ALL }, null, null
                       )
                   )
        );
        assertTrue("queue.getEventList topic 4 should returns correct list", listContentEqueals(
                       new Object[]
                           { queuedEvent2 },
                       queue.getEventList(new String[]
                                              { BaseFilterTestController.ALL + BaseFilterTestController.EVENT2 }, null, null
                       )
                   )
        );
    }
    
    private boolean listContentEqueals(final Object[] expect, final List<?> actual)
    {
        if (expect.length != actual.size())
        {
            return false;
        }
        final Map<Object, Object> expectIndex = new HashMap<Object, Object>();
        final Map<Object, Object> actualIndex = new HashMap<Object, Object>();
        
        for (final Object e : expect)
        {
            expectIndex.put(e, e);
        }
        
        for (final Object a : actual)
        {
            actualIndex.put(a, a);
        }
        
        for (final Object key : expectIndex.keySet())
        {
            if (actualIndex.get(key) == null)
            {
                return false;
            }
        }
        
        for (final Object key : actualIndex.keySet())
        {
            if (expectIndex.get(key) == null)
            {
                return false;
            }
        }
        
        return true;
    }
    
    @Test(timeout = 13000)
    public void test15PeriodicJob() throws Exception
    {
        final IQueue queue = this.eventDispatcher.getQueue(BasePeriodicJobTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BasePeriodicJobTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BasePeriodicJobTestController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(10, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        assertEquals("Expect correct QueueSignal", "COUNTER_1", tracingObject.getTracingEventList().get(tracingEventPosition).getSignal());
        tracingEventPosition++;
        
        // 4. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        assertEquals("Expect correct QueueSignal", "COUNTER_2", tracingObject.getTracingEventList().get(tracingEventPosition).getSignal());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        assertEquals("Expect correct QueueSignal", "COUNTER_3", tracingObject.getTracingEventList().get(tracingEventPosition).getSignal());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
    }
    
    @Test(timeout = 25000)
    public void test16GetJobDispatcherWorkflow() throws InterruptedException
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseServiceTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = (CountDownLatch) queue.getStatePropertyBlock().getProperty(BaseServiceTestController.EVENT_PROPERTY_LATCH);
        
        final Event event1 = new Event(BaseServiceTestController.RESCHEDULE_EVENT1, new HashMap<String, Object>());
        this.eventAdmin.sendEvent(event1);
        
        try
        {
            Thread.sleep(1000);
        }
        catch (final Exception e)
        {
        }
        
        final Event event2 = new Event(BaseServiceTestController.RESCHEDULE_EVENT2, new HashMap<String, Object>());
        this.eventAdmin.sendEvent(event2);
        
        try
        {
            Thread.sleep(1000);
        }
        catch (final Exception e)
        {
        }
        
        final Event event3 = new Event(BaseServiceTestController.RESCHEDULE_EVENT3, new HashMap<String, Object>());
        this.eventAdmin.sendEvent(event3);
        
        try
        {
            latch.await(10, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        Thread.sleep(3000);
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        for (int i = 0; i < 3; i++)
        {
            // a. Schedule Event
            
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            tracingEventPosition++;
            
            // b. remove Event
            
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Event removed", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            tracingEventPosition++;
            
            // c. Topic signal
            
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Signal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            String signal = BaseServiceTestController.RESCHEDULE_EVENT1;
            if (i == 1)
            {
                signal = BaseServiceTestController.RESCHEDULE_EVENT2;
            }
            else if (i == 2)
            {
                signal = BaseServiceTestController.RESCHEDULE_EVENT3;
            }
            assertEquals("Expect correct topic signal", signal, tracingObject.getTracingEventList().get(tracingEventPosition).getSignal());
            tracingEventPosition++;
            
            // d remove event signal
            
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
            assertEquals("Expect Signal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
            tracingEventPosition++;
        }
    }
    
    @Test(timeout = 7000)
    public void test17SimpleRegistrationForEventDispatcherWorkflow()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseEventRegistrationTestController.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseEventRegistrationTestController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseEventRegistrationTestController.EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 4. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
    }
    
    @Test(timeout = 5000)
    public void test18TypedControllerBinding()
    {
        final IQueue queue = this.eventDispatcher.getQueue(BaseTestTypeMatchingController.QUEUE_ID);
        
        if (queue == null)
        {
            // TODO remove me
            System.out.println("skipt test type mapped controller => queue is not created configuration (travis ci problem)");
            return;
        }
        assertNotNull("queue should not be null", queue);
        
        final TracingObject tracingObject = (TracingObject) queue.getStatePropertyBlock().getProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT);
        assertNotNull("tracingObject should not be null", tracingObject);
        
        int tracingEventPosition = 0;
        final CountDownLatch latch = new CountDownLatch(1);
        
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(BaseTestTypeMatchingController.EVENT_PROPERTY_LATCH, latch);
        final Event event = new Event(BaseTestTypeMatchingController.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        try
        {
            latch.await(5, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
        
        // 1. Queue Observe
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Queue observer", TracingEvent.ON_QUEUE_ATTACH, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 2. Schedule Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        if (tracingObject.getTracingEventList().get(tracingEventPosition).getMethode() == TracingEvent.ON_QUEUE_ATTACH)
        {
            // TODO find reason for this
            
            tracingEventPosition++;
            assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        }
        assertEquals("Expect Event scheduled", TracingEvent.ON_EVENT_SCHEDULED, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 3. Fire Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Fire Event", TracingEvent.ON_FIRE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 4. Remove Event
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Remove Event", TracingEvent.ON_REMOVE_EVENT, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 5. Signal
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect QueueSignal", TracingEvent.ON_QUEUE_SIGNAL, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
        // 6. Job Done
        
        assertTrue("tracingEventLists should contains item " + tracingEventPosition, tracingObject.getTracingEventList().size() > tracingEventPosition);
        assertEquals("Expect Job Done", TracingEvent.ON_JOB_DONE, tracingObject.getTracingEventList().get(tracingEventPosition).getMethode());
        tracingEventPosition++;
        
    }
}

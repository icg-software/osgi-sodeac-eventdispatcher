/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.runner.providertests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.inject.Inject;

import org.junit.Before;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;
import org.sodeac.eventdispatcher.api.IEventDispatcher;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueEventResult;
import org.sodeac.eventdispatcher.itest.components.scheduleresult.ScheduleResultTestController1;
import org.sodeac.eventdispatcher.itest.components.scheduleresult.ScheduleResultTestController2;
import org.sodeac.eventdispatcher.itest.runner.AbstractIT;

@FixMethodOrder(MethodSorters.NAME_ASCENDING)
// @Ignore
public class ScheduleResultIT extends AbstractIT
{
    @Inject
    private BundleContext bundleContext;
    
    @Inject
    private IEventDispatcher eventDispatcher;
    
    @Inject
    private EventAdmin eventAdmin;
    
    @Before
    public void setUp()
    { }
    
    @Test
    public void test00ComponentInstance()
    {
        super.waitQueueIsUp(this.eventDispatcher, ScheduleResultTestController1.QUEUE_ID, 3000);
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
    
    @Test(timeout = 12000)
    public void test01SimplestScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 2000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController1.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_DONE, true);
        final Event event = new Event(ScheduleResultTestController1.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController1.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertTrue("event should be scheduled", result.isQeueued());
        assertFalse("result should not contains errors", result.hasErrors());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000, expected = java.util.concurrent.TimeoutException.class)
    public void test02TimeoutScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 2000L;
        final long maxwaitTime = 1000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController1.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_DONE, true);
        final Event event = new Event(ScheduleResultTestController1.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController1.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        
    }
    
    @Test(timeout = 12000)
    public void test03SetDoneFalseScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController1.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_DONE, false);
        final Event event = new Event(ScheduleResultTestController1.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController1.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertFalse("result should not contains errors", result.hasErrors());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test04SetDoneFalseAndManErrorScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController1.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_DONE, false);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_MANUAL_ADD_EXCEPTION, new Exception("ManualError"));
        final Event event = new Event(ScheduleResultTestController1.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController1.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertTrue("result should not contains errors", result.hasErrors());
        assertEquals("result should contains 1 error", 1, result.getErrorList().size());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test05SetDoneFalseAndThrowsErrorScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController1.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_DONE, false);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_THROWS_EXCEPTION, new RuntimeException("ManualError"));
        final Event event = new Event(ScheduleResultTestController1.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController1.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertTrue("result should not contains errors", result.hasErrors());
        assertEquals("result should contains 1 error", 1, result.getErrorList().size());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test06SetDoneFalseAndManuExceptionAndThrowsErrorScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController1.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_SCHEDULE_DONE, false);
        eventProperties.put(ScheduleResultTestController1.PROPERTY_MANUAL_ADD_EXCEPTION, new Exception("ManualError"));
        eventProperties.put(ScheduleResultTestController1.PROPERTY_THROWS_EXCEPTION, new RuntimeException("ManualError"));
        final Event event = new Event(ScheduleResultTestController1.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController1.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertTrue("result should not contains errors", result.hasErrors());
        assertEquals("result should contains 2 error", 2, result.getErrorList().size());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test11SimplestScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 2000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController2.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_DONE, true);
        final Event event = new Event(ScheduleResultTestController2.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController2.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertTrue("event should be scheduled", result.isQeueued());
        assertFalse("result should not contains errors", result.hasErrors());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000, expected = java.util.concurrent.TimeoutException.class)
    public void test12TimeoutScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 2000L;
        final long maxwaitTime = 1000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController2.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_DONE, true);
        final Event event = new Event(ScheduleResultTestController2.SCHEDULE_EVENT, eventProperties);
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController2.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        
    }
    
    @Test(timeout = 12000)
    public void test13SetDoneFalseScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController2.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_DONE, false);
        final Event event = new Event(ScheduleResultTestController2.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController2.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertFalse("result should not contains errors", result.hasErrors());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test14SetDoneFalseAndManErrorScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController2.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_DONE, false);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_MANUAL_ADD_EXCEPTION, new Exception("ManualError"));
        final Event event = new Event(ScheduleResultTestController2.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController2.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertTrue("result should not contains errors", result.hasErrors());
        assertEquals("result should contains 1 error", 1, result.getErrorList().size());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test15SetDoneFalseAndThrowsErrorScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController2.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_DONE, false);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_THROWS_EXCEPTION, new RuntimeException("ManualError"));
        final Event event = new Event(ScheduleResultTestController2.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController2.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertTrue("result should not contains errors", result.hasErrors());
        assertEquals("result should contains 1 error", 1, result.getErrorList().size());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
    
    @Test(timeout = 12000)
    public void test16SetDoneFalseAndManuExceptionAndThrowsErrorScheduleResultWorkflow() throws InterruptedException, ExecutionException, TimeoutException
    {
        final long scheduleTime = 1000L;
        final long maxwaitTime = 3000L;
        final IQueue queue = this.eventDispatcher.getQueue(ScheduleResultTestController2.QUEUE_ID);
        assertNotNull("queue should not be null", queue);
        
        final Map<String, Object> bridge = new HashMap<String, Object>();
        final Map<String, Object> eventProperties = new HashMap<String, Object>();
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_TIME, scheduleTime);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_BRIDGE, bridge);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_SCHEDULE_DONE, false);
        eventProperties.put(ScheduleResultTestController2.PROPERTY_MANUAL_ADD_EXCEPTION, new Exception("ManualError"));
        eventProperties.put(ScheduleResultTestController2.PROPERTY_THROWS_EXCEPTION, new RuntimeException("ManualError"));
        final Event event = new Event(ScheduleResultTestController2.SCHEDULE_EVENT, eventProperties);
        final long ts1 = System.currentTimeMillis();
        this.eventAdmin.sendEvent(event);
        
        final Future<IQueueEventResult> resultFuture = (Future<IQueueEventResult>) bridge.get(ScheduleResultTestController2.PROPERTY_FUTURE);
        assertNotNull("resultFuture should not be null", resultFuture);
        final IQueueEventResult result = resultFuture.get(maxwaitTime, TimeUnit.MILLISECONDS);
        assertNotNull("result should not be null", result);
        final long ts2 = System.currentTimeMillis();
        
        assertTrue("future should be done", resultFuture.isDone());
        assertFalse("event should be scheduled", result.isQeueued());
        assertTrue("result should not contains errors", result.hasErrors());
        assertEquals("result should contains 2 error", 2, result.getErrorList().size());
        final long timeDiff = ts2 - ts1;
        assertTrue("ScheduleTime should be in Tolarance " + scheduleTime + " (+/- 150ms) . Actual: " + timeDiff, super.checkTimeMeasure(scheduleTime, timeDiff, 150, -1));
        
    }
}

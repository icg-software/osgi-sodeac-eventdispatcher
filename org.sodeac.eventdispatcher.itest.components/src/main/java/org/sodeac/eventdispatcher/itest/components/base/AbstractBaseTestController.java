/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.components.base;

import java.util.concurrent.CountDownLatch;

import org.osgi.service.event.Event;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.IQueuedEvent;
import org.sodeac.eventdispatcher.itest.components.TracingEvent;
import org.sodeac.eventdispatcher.itest.components.TracingObject;

public class AbstractBaseTestController
{
    public static final String EVENT_PROPERTY_LATCH = "LATCH";
    public static final String SIGNAL_REMOVE_EVENT = "REMOVE_EVENT";
    
    protected TracingObject tracingObject = new TracingObject();
    protected CountDownLatch latch = null;
    
    public void onQueueDetach(final IQueue queue)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_QUEUE_DETACH, queue));
    }
    
    public void onQueueAttach(final IQueue queue)
    {
        queue.getStatePropertyBlock().setProperty(TracingObject.PROPERTY_KEY_TRACING_OBJECT, this.tracingObject);
        
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_QUEUE_ATTACH, queue));
    }
    
    public void onRemovedEvent(final IQueuedEvent event)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_REMOVE_EVENT, event));
        event.getQueue().signal(SIGNAL_REMOVE_EVENT);
    }
    
    public void onFiredEvent(final Event event, final IQueue queue)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_FIRE_EVENT, queue));
    }
    
    public void onTaskDone(final IQueue queue, final IQueueTask job)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_JOB_DONE, job));
        if (this.latch != null)
        {
            this.latch.countDown();
        }
    }
    
    public void onTaskTimeout(final IQueue queue, final IQueueTask job)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_JOB_TIMEOUT, job));
        if (this.latch != null)
        {
            this.latch.countDown();
        }
    }
    
    public void onTaskError(final IQueue queue, final IQueueTask job, final Throwable exception)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_JOB_ERROR, job, (Exception) exception));
        if (this.latch != null)
        {
            this.latch.countDown();
        }
    }
    
    public void onQueueSignal(final IQueue queue, final String signal)
    {
        this.tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_QUEUE_SIGNAL, queue, signal));
    }
}

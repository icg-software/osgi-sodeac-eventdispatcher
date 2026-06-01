/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.components;

import org.osgi.service.event.Event;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.IQueuedEvent;

public class TracingEvent
{
    public static final int ON_QUEUE_ATTACH = 1;
    public static final int ON_EVENT_SCHEDULED = 2;
    public static final int ON_REMOVE_EVENT = 3;
    public static final int ON_FIRE_EVENT = 4;
    public static final int ON_JOB_DONE = 5;
    public static final int ON_JOB_TIMEOUT = 6;
    public static final int ON_JOB_ERROR = 7;
    public static final int ON_QUEUE_SIGNAL = 8;
    
    public static final int SEND_EVENT = 30;
    
    public static final int ON_QUEUE_DETACH = 99;
    
    public TracingEvent(final int methode, final IQueue queue)
    {
        super();
        this.timestamp = System.currentTimeMillis();
        this.queue = queue;
        this.methode = methode;
    }
    
    public TracingEvent(final int methode, final IQueue queue, final String signal)
    {
        super();
        this.timestamp = System.currentTimeMillis();
        this.queue = queue;
        this.methode = methode;
        this.signal = signal;
    }
    
    public TracingEvent(final int methode, final IQueue queue, final Event event)
    {
        super();
        this.timestamp = System.currentTimeMillis();
        this.queue = queue;
        this.methode = methode;
        this.rawEvent = event;
    }
    
    public TracingEvent(final int methode, final IQueuedEvent event)
    {
        super();
        this.timestamp = System.currentTimeMillis();
        this.queue = event.getQueue();
        this.event = event;
        this.methode = methode;
    }
    
    public TracingEvent(final int methode, final IQueueTask job)
    {
        super();
        this.timestamp = System.currentTimeMillis();
        this.job = job;
        this.methode = methode;
    }
    
    public TracingEvent(final int methode, final IQueueTask job, final Exception exception)
    {
        super();
        this.timestamp = System.currentTimeMillis();
        this.job = job;
        this.methode = methode;
        this.exception = exception;
    }
    
    private final long timestamp;
    private final int methode;
    private IQueue queue;
    private IQueuedEvent event;
    private IQueueTask job;
    private Exception exception;
    private String signal;
    private Event rawEvent;
    
    public long getTimestamp()
    {
        return this.timestamp;
    }
    
    public int getMethode()
    {
        return this.methode;
    }
    
    public IQueue getQueue()
    {
        return this.queue;
    }
    
    public IQueuedEvent getEvent()
    {
        return this.event;
    }
    
    public Event getRawEvent()
    {
        return this.rawEvent;
    }
    
    public IQueueTask getJob()
    {
        return this.job;
    }
    
    public Exception getException()
    {
        return this.exception;
    }
    
    public String getSignal()
    {
        return this.signal;
    }
}

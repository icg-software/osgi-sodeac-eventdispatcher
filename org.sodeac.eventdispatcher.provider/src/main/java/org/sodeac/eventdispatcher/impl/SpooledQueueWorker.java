/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

public class SpooledQueueWorker
{
    public SpooledQueueWorker(final QueueImpl queue, final long wakeupTime)
    {
        super();
        this.queue = queue;
        this.wakeupTime = wakeupTime;
    }
    
    private final QueueImpl queue;
    private final long wakeupTime;
    private volatile boolean valid = true;
    
    public QueueImpl getQueue()
    {
        return this.queue;
    }
    
    public long getWakeupTime()
    {
        return this.wakeupTime;
    }
    
    public boolean isValid()
    {
        return this.valid;
    }
    
    public void setValid(final boolean valid)
    {
        this.valid = valid;
    }
}

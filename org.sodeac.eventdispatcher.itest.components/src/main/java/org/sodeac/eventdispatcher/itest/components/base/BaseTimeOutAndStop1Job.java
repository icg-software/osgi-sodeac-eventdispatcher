/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.components.base;

import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.IQueueTaskContext;

public class BaseTimeOutAndStop1Job implements IQueueTask
{
    private final long sleepValue;
    
    public BaseTimeOutAndStop1Job(final long sleepValue)
    {
        super();
        this.sleepValue = sleepValue;
    }
    
    @Override
    public void run(final IQueueTaskContext taskContext)
    {
        final IQueue queue = taskContext.getQueue();
        
        try
        {
            // System.out.printf("++ %s 1Job: 1 sleep: %d%n", LocalTime.now(),
            // this.sleepValue);
            Thread.sleep(this.sleepValue);
            // System.out.printf("++ %s 1Job: 2 after sleep%n", LocalTime.now());
        }
        catch (final InterruptedException e)
        {
            queue.signal("INTERRUPT");
            Thread.currentThread().interrupt();
            // System.out.printf("++ %s 1Job: 3 in interrupt%n", LocalTime.now());
            return;
        }
        queue.signal("JOB_DONE_SIGNAL");
        // System.out.printf("++ %s 1Job: 4 Job done%n", LocalTime.now());
    }
    
}

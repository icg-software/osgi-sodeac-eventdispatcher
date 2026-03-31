/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.components.base;

import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.IQueueTaskContext;
import org.sodeac.eventdispatcher.api.ITaskControl;
import org.sodeac.eventdispatcher.itest.components.TracingEvent;
import org.sodeac.eventdispatcher.itest.components.TracingObject;

public class BaseRecreateTestJob implements IQueueTask
{
    private final long sleepValue;
    private final String signal;
    
    public BaseRecreateTestJob(final long sleepValue, final String signal)
    {
        super();
        this.sleepValue = sleepValue;
        this.signal = signal;
    }
    
    @Override
    public void run(final IQueueTaskContext taskContext)
    {
        final IQueue queue = taskContext.getQueue();
        final ITaskControl taskControl = taskContext.getTaskControl();
        final IPropertyBlock propertyBlock = taskContext.getTaskPropertyBlock();
        
        final TracingObject tracingObject = (TracingObject) propertyBlock.getProperty(TracingObject.class.getName());
        final long timeOutTimeStamp = System.currentTimeMillis() + this.sleepValue;
        
        while (timeOutTimeStamp > System.currentTimeMillis())
        {
            try
            {
                Thread.sleep(1000);
            }
            catch (final Exception e)
            {
                e.printStackTrace();
            }
            
            tracingObject.getTracingEventList().add(new TracingEvent(TracingEvent.ON_QUEUE_SIGNAL, queue, this.signal + "_" + taskControl.isInTimeout()));
        }
    }
    
    @Override
    public String toString()
    {
        return super.toString() + "_" + this.signal;
    }
    
}

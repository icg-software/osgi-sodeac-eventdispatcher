/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.itest.components.base;

import org.sodeac.eventdispatcher.api.IPeriodicQueueTask;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTaskContext;
import org.sodeac.eventdispatcher.api.ITaskControl;

public class PeriodicTestJob implements IPeriodicQueueTask
{
    
    private int counter = 0;
    
    @Override
    public void run(final IQueueTaskContext taskContext)
    {
        final IQueue queue = taskContext.getQueue();
        final ITaskControl taskControl = taskContext.getTaskControl();
        
        if (this.counter < 3)
        {
            this.counter++;
            queue.signal("COUNTER_" + this.counter);
            return;
        }
        taskControl.setDone();
        
    }
    
    @Override
    public long getPeriodicRepetitionInterval()
    {
        return 2000;
    }
}

/*******************************************************************************
 * Copyright (c) 2019 Sebastian Palarus
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 *
 * Contributors:
 *     Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.common.queueservice;

import org.osgi.service.component.annotations.Component;
import org.sodeac.eventdispatcher.api.EventDispatcherConstants;
import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueService;
import org.sodeac.eventdispatcher.api.IQueueTaskContext;
import org.sodeac.eventdispatcher.api.ITaskControl;

@Component
        (
                service = IQueueService.class,
                property =
                        {
                                EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER + "=" + "(org.sodeac.eventdispatcher.common.queueservice.TimeOutServiceAdapter=*)",
                                EventDispatcherConstants.PROPERTY_PERIODIC_REPETITION_INTERVAL + "= 108000",
                                EventDispatcherConstants.PROPERTY_SERVICE_ID + "=" + TimeOutService.SERVICE_ID
                        }
        )
public class TimeOutService implements IQueueService
{

    public static final String SERVICE_ID = "org.sodeac.eventdispatcher.common.queueservice.timeout";

    @Override
    public void run(final IQueueTaskContext taskContext)
    {
        final IQueue queue = taskContext.getQueue();
        final ITaskControl taskControl = taskContext.getTaskControl();
        final IPropertyBlock propertyBlock = taskContext.getTaskPropertyBlock();

        final TimeOutServiceAdapter adapter = queue.getConfigurationPropertyBlock().getAdapter(TimeOutServiceAdapter.class);
        final long nextTimeOut = adapter.calculateNextTimeOutTimestamp();

        if(nextTimeOut <= System.currentTimeMillis())
        {
            adapter.onTimeout(queue, propertyBlock, taskControl);
            queue.getConfigurationPropertyBlock().removeAdapter(TimeOutServiceAdapter.class);
            return;
        }
        taskControl.setExecutionTimestamp(nextTimeOut, true);

    }

}

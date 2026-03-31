/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import org.sodeac.eventdispatcher.api.IMetrics;
import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueueTask;

public class TaskContainer
{
    private IQueueTask task;
    private String id;
    private IPropertyBlock properties;
    private IMetrics metrics;
    private TaskControlImpl taskControl;
    private boolean namedTask = false;
    
    public IQueueTask getTask()
    {
        return this.task;
    }
    
    public void setTask(final IQueueTask task)
    {
        this.task = task;
    }
    
    public String getId()
    {
        return this.id;
    }
    
    public void setId(final String id)
    {
        this.id = id;
    }
    
    public IPropertyBlock getPropertyBlock()
    {
        return this.properties;
    }
    
    public void setPropertyBlock(final IPropertyBlock properties)
    {
        this.properties = properties;
    }
    
    public IMetrics getMetrics()
    {
        return this.metrics;
    }
    
    public void setMetrics(final IMetrics metrics)
    {
        this.metrics = metrics;
    }
    
    public TaskControlImpl getTaskControl()
    {
        return this.taskControl;
    }
    
    public void setTaskControl(final TaskControlImpl taskControl)
    {
        this.taskControl = taskControl;
    }
    
    public boolean isNamedTask()
    {
        return this.namedTask;
    }
    
    public void setNamedTask(final boolean namedTask)
    {
        this.namedTask = namedTask;
    }
}

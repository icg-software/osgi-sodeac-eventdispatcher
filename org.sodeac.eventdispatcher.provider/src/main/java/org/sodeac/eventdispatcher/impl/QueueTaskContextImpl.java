package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.sodeac.eventdispatcher.api.IMetrics;
import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.IQueueTaskContext;
import org.sodeac.eventdispatcher.api.ITaskControl;

public class QueueTaskContextImpl implements IQueueTaskContext
{
    private IQueue queue;
    private TaskContainer dueTask;
    private List<IQueueTask> currentProcessedTaskList;
    private final List<IQueueTask> currentProcessedTaskListWritable;
    private final List<IQueueTask> currentProcessedTaskListReadOnly;
    private final List<TaskContainer> dueTaskList;
    
    public QueueTaskContextImpl(final List<TaskContainer> dueTaskList)
    {
        super();
        this.dueTaskList = dueTaskList;
        this.currentProcessedTaskListWritable = new ArrayList<IQueueTask>();
        this.currentProcessedTaskListReadOnly = Collections.unmodifiableList(this.currentProcessedTaskListWritable);
    }
    
    @Override
    public IQueue getQueue()
    {
        return this.queue;
    }
    
    @Override
    public IMetrics getTaskMetrics()
    {
        return this.dueTask.getMetrics();
    }
    
    @Override
    public IPropertyBlock getTaskPropertyBlock()
    {
        return this.dueTask.getPropertyBlock();
    }
    
    @Override
    public ITaskControl getTaskControl()
    {
        return this.dueTask.getTaskControl();
    }
    
    @Override
    public List<IQueueTask> currentProcessedTaskList()
    {
        if (this.currentProcessedTaskList == null)
        {
            this.currentProcessedTaskListWritable.clear();
            for (final TaskContainer taskContainer : this.dueTaskList)
            {
                this.currentProcessedTaskListWritable.add(taskContainer.getTask());
            }
        }
        this.currentProcessedTaskList = this.currentProcessedTaskListReadOnly;
        return this.currentProcessedTaskList;
    }
    
    public void setQueue(final IQueue queue)
    {
        this.queue = queue;
    }
    
    public void resetCurrentProcessedTaskList()
    {
        this.currentProcessedTaskList = null;
        if (!this.currentProcessedTaskListWritable.isEmpty())
        {
            this.currentProcessedTaskListWritable.clear();
        }
    }
    
    public void setDueTask(final TaskContainer dueTask)
    {
        this.dueTask = dueTask;
    }
}

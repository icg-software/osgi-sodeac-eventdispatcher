/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock;

import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.IMetrics;

public class DispatcherGuardian extends Thread
{
    public static final long DEFAULT_WAIT_TIME = 108 * 108 * 13;
    
    public DispatcherGuardian(final EventDispatcherImpl dispatcher)
    {
        super();
        this.eventDispatcher = this.eventDispatcher;
        this.taskTimeOutIndex = new HashMap<QueueImpl, TaskObservable>();
        
        this.taskTimeOutIndexLock = new ReentrantReadWriteLock(true);
        this.taskTimeOutIndexReadLock = this.taskTimeOutIndexLock.readLock();
        this.taskTimeOutIndexWriteLock = this.taskTimeOutIndexLock.writeLock();
        super.setDaemon(true);
        super.setName(DispatcherGuardian.class.getSimpleName() + " " + dispatcher.getId());
    }
    
    private volatile EventDispatcherImpl eventDispatcher = null;
    private volatile boolean go = true;
    private volatile boolean isUpdateNotified = false;
    private final Object waitMonitor = new Object();
    private volatile Map<QueueImpl, TaskObservable> taskTimeOutIndex = null;
    private final ReentrantReadWriteLock taskTimeOutIndexLock;
    private final ReadLock taskTimeOutIndexReadLock;
    private final WriteLock taskTimeOutIndexWriteLock;
    
    private volatile long currentWait = -1;
    
    @Override
    public void run()
    {
        long nextTimeOutTimeStamp = -1;
        List<QueueImpl> timeOutList = null;
        List<TaskObservable> removeTaskObservableList = null;
        boolean inTimeOut = false;
        
        while (this.go)
        {
            nextTimeOutTimeStamp = -1;
            if (timeOutList != null)
            {
                timeOutList.clear();
            }
            if (removeTaskObservableList != null)
            {
                removeTaskObservableList.clear();
            }
            
            this.taskTimeOutIndexReadLock.lock();
            
            try
            {
                final long currentTimeStamp = System.currentTimeMillis();
                long heartBeatTimeOut = -1;
                long lastHeartBeat = -1;
                long heartBeatTimeOutStamp = -1;
                TaskContainer task = null;
                
                // Task TimeOut
                
                for (final Entry<QueueImpl, TaskObservable> entry : this.taskTimeOutIndex.entrySet())
                {
                    inTimeOut = false;
                    task = entry.getKey().getCurrentRunningTask();
                    
                    if ((task == null) || (task != entry.getValue().task))
                    {
                        if (removeTaskObservableList == null)
                        {
                            removeTaskObservableList = new ArrayList<TaskObservable>();
                        }
                        removeTaskObservableList.add(entry.getValue());
                    }
                    
                    // Task Timeout
                    
                    final Long taskTimeOut = entry.getValue().taskTimeOut;
                    
                    if ((taskTimeOut != null) && (taskTimeOut.longValue() > 0))
                    {
                        if (taskTimeOut.longValue() <= currentTimeStamp)
                        {
                            if (timeOutList == null)
                            {
                                timeOutList = new ArrayList<QueueImpl>();
                            }
                            timeOutList.add(entry.getKey());
                            inTimeOut = true;
                        }
                        else
                        {
                            if (nextTimeOutTimeStamp < 0)
                            {
                                nextTimeOutTimeStamp = taskTimeOut.longValue();
                            }
                            else if (nextTimeOutTimeStamp > taskTimeOut.longValue())
                            {
                                nextTimeOutTimeStamp = taskTimeOut.longValue();
                            }
                        }
                    }
                    
                    if (inTimeOut)
                    {
                        continue;
                    }
                    
                    // HeartBeat Timeout
                    
                    heartBeatTimeOutStamp = -1;
                    
                    if (task != null)
                    {
                        heartBeatTimeOut = task.getTaskControl().getHeartbeatTimeout();
                        if (heartBeatTimeOut > 0)
                        {
                            try
                            {
                                lastHeartBeat = (Long) task.getMetrics().getQualityValue(IMetrics.QUALITY_VALUE_LAST_HEARTBEAT);
                                heartBeatTimeOutStamp = lastHeartBeat + heartBeatTimeOut;
                                if (lastHeartBeat > 0)
                                {
                                    if (heartBeatTimeOutStamp <= currentTimeStamp)
                                    {
                                        if (timeOutList == null)
                                        {
                                            timeOutList = new ArrayList<QueueImpl>();
                                        }
                                        timeOutList.add(entry.getKey());
                                        inTimeOut = true;
                                    }
                                    else
                                    {
                                        if (nextTimeOutTimeStamp > heartBeatTimeOutStamp)
                                        {
                                            nextTimeOutTimeStamp = heartBeatTimeOutStamp;
                                        }
                                    }
                                }
                            }
                            catch (final Exception e)
                            {
                                log(LogService.LOG_ERROR, "Error while check heartbeat timeout", e);
                            }
                        }
                    }
                }
                
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while run DispatcherGuardian", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while run DispatcherGuardian", e);
            }
            
            this.taskTimeOutIndexReadLock.unlock();
            
            if (timeOutList != null)
            {
                for (final QueueImpl queue : timeOutList)
                {
                    queue.checkTimeOut();
                }
            }
            
            if ((removeTaskObservableList != null) && (!removeTaskObservableList.isEmpty()))
            {
                this.taskTimeOutIndexWriteLock.lock();
                
                try
                {
                    for (final TaskObservable taskObservable : removeTaskObservableList)
                    {
                        final TaskObservable toRemoveObservable = this.taskTimeOutIndex.get(taskObservable.queue);
                        if (toRemoveObservable == null)
                        {
                            continue;
                        }
                        if (toRemoveObservable != taskObservable)
                        {
                            continue;
                        }
                        
                        final TaskContainer task = taskObservable.queue.getCurrentRunningTask();
                        if ((task == null) || (task != taskObservable.task))
                        {
                            this.taskTimeOutIndex.remove(taskObservable.queue);
                        }
                    }
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "Exception while run DispatcherGuardian", e);
                }
                catch (final Error e)
                {
                    log(LogService.LOG_ERROR, "Error while run DispatcherGuardian", e);
                }
                
                this.taskTimeOutIndexWriteLock.unlock();
            }
            
            try
            {
                synchronized (this.waitMonitor)
                {
                    if (this.go)
                    {
                        if (this.isUpdateNotified)
                        {
                            this.isUpdateNotified = false;
                        }
                        else
                        {
                            long waitTime = nextTimeOutTimeStamp - System.currentTimeMillis();
                            if (waitTime > DEFAULT_WAIT_TIME)
                            {
                                waitTime = DEFAULT_WAIT_TIME;
                            }
                            if (nextTimeOutTimeStamp < 0)
                            {
                                waitTime = DEFAULT_WAIT_TIME;
                            }
                            if (waitTime > 0)
                            {
                                this.currentWait = System.currentTimeMillis() + waitTime;
                                this.waitMonitor.wait(waitTime);
                                this.currentWait = -1;
                            }
                        }
                    }
                }
            }
            catch (final InterruptedException e)
            {
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while run Dispatcher DispatcherGuardian", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while run Dispatcher DispatcherGuardian", e);
            }
        }
    }
    
    public void registerTimeOut(final QueueImpl queue, final TaskContainer task)
    {
        final TaskControlImpl taskControl = task.getTaskControl();
        if (taskControl == null)
        {
            return;
        }
        
        final long timeOutTimeStamp = taskControl.getTimeout() + System.currentTimeMillis();
        
        this.taskTimeOutIndexWriteLock.lock();
        try
        {
            TaskObservable taskObservable = this.taskTimeOutIndex.get(queue);
            if (taskObservable == null)
            {
                taskObservable = new TaskObservable();
                taskObservable.queue = queue;
                this.taskTimeOutIndex.put(queue, taskObservable);
            }
            if (taskControl.getTimeout() > 0)
            {
                taskObservable.task = task;
                taskObservable.taskTimeOut = timeOutTimeStamp;
            }
            else if (taskControl.getHeartbeatTimeout() > 0)
            {
                taskObservable.task = task;
            }
            else
            {
                return;
            }
        }
        finally
        {
            this.taskTimeOutIndexWriteLock.unlock();
        }
        
        boolean notify = false;
        synchronized (this.waitMonitor)
        {
            this.isUpdateNotified = true;
            if (this.currentWait > 0)
            {
                if ((timeOutTimeStamp > 0) && (timeOutTimeStamp < this.currentWait))
                {
                    notify = true;
                }
                else
                {
                    final long heartBeatTimeOut = task.getTaskControl().getHeartbeatTimeout();
                    if (heartBeatTimeOut > 0)
                    {
                        try
                        {
                            final long lastHeartBeat = (Long) task.getMetrics().getQualityValue(IMetrics.QUALITY_VALUE_LAST_HEARTBEAT);
                            if (lastHeartBeat > 0)
                            {
                                final long heartBeatTimeOutStamp = lastHeartBeat + heartBeatTimeOut;
                                if (heartBeatTimeOutStamp < this.currentWait)
                                {
                                    notify = true;
                                }
                            }
                        }
                        catch (final Exception e)
                        {
                            log(LogService.LOG_ERROR, "Error while check heartbeat timeout", e);
                        }
                    }
                }
            }
            
            if (notify)
            {
                try
                {
                    this.waitMonitor.notify();
                }
                catch (final Exception e)
                {
                }
                catch (final Error e)
                {
                }
            }
        }
        
    }
    
    public void unregisterTimeOut(final QueueImpl queue, final TaskContainer task)
    {
        this.taskTimeOutIndexWriteLock.lock();
        try
        {
            final TaskObservable taskObservable = this.taskTimeOutIndex.get(queue);
            if (taskObservable != null)
            {
                if ((taskObservable.task != null) && (taskObservable.task == task))
                {
                    this.taskTimeOutIndex.remove(queue);
                }
            }
        }
        finally
        {
            this.taskTimeOutIndexWriteLock.unlock();
        }
    }
    
    public void stopGuardian()
    {
        this.go = false;
        synchronized (this.waitMonitor)
        {
            try
            {
                this.waitMonitor.notify();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while stop DispatcherGuardian", e);
            }
        }
    }
    
    private void log(final int logServiceLevel, final String logMessage, final Throwable e)
    {
        this.eventDispatcher.log(logServiceLevel, logMessage, e);
    }
    
    private class TaskObservable
    {
        public Long taskTimeOut = null;
        public TaskContainer task = null;
        public QueueImpl queue = null;
    }
    
}

/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import org.osgi.service.log.LogService;
import org.sodeac.multichainlist.ChainView;
import org.sodeac.multichainlist.MultiChainList;
import org.sodeac.multichainlist.Node;
import org.sodeac.multichainlist.Snapshot;

public class SpooledQueueWorkerScheduler extends Thread
{
    public static final long DEFAULT_WAIT_TIME = 108 * 108 * 7;
    
    public SpooledQueueWorkerScheduler(final EventDispatcherImpl eventDispatcher)
    {
        super();
        this.eventDispatcher = eventDispatcher;
        
        this.scheduledList = new MultiChainList<SpooledQueueWorker>();
        this.scheduledChain = this.scheduledList.createChainView(null);
        
        super.setDaemon(true);
        super.setName(SpooledQueueWorkerScheduler.class.getSimpleName() + " " + eventDispatcher.getId());
    }
    
    private EventDispatcherImpl eventDispatcher = null;
    private volatile boolean go = true;
    private volatile boolean isUpdateNotified = false;
    private volatile long currentWait = -1;
    
    private final Object waitMonitor = new Object();
    private MultiChainList<SpooledQueueWorker> scheduledList = null;
    private ChainView<SpooledQueueWorker> scheduledChain = null;
    
    protected SpooledQueueWorker scheduleQueueWorker(final QueueImpl queue, final long wakeUpTime)
    {
        final SpooledQueueWorker spooledQueueWorker = new SpooledQueueWorker(queue, wakeUpTime);
        this.scheduledList.defaultLinker().append(spooledQueueWorker);
        
        synchronized (this.waitMonitor)
        {
            this.isUpdateNotified = true;
            if (this.currentWait > 0)
            {
                if (wakeUpTime < this.currentWait)
                {
                    this.waitMonitor.notify();
                }
            }
        }
        
        return spooledQueueWorker;
    }
    
    @Override
    public void run()
    {
        SpooledQueueWorker worker;
        long spoolCleanRun = 0;
        while (this.go)
        {
            long minWakeUpTimestamp = -1;
            
            final long now = System.currentTimeMillis();
            
            if (spoolCleanRun < now - DEFAULT_WAIT_TIME)
            {
                try
                {
                    spoolCleanRun = now;
                    this.eventDispatcher.checkTimeoutWorker();
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "clean worker spooler", e);
                }
                catch (final Error e)
                {
                    log(LogService.LOG_ERROR, "clean worker spooler", e);
                }
            }
            
            try
            {
                final Snapshot<SpooledQueueWorker> snapshot = this.scheduledChain.createImmutableSnapshot();
                try
                {
                    for (final Node<SpooledQueueWorker> workerNode : snapshot.nodeIterable())
                    {
                        worker = workerNode.getElement();
                        if (worker == null)
                        {
                            workerNode.unlinkFromChain(snapshot.getChainName());
                            continue;
                        }
                        if (!worker.isValid())
                        {
                            workerNode.unlinkFromChain(snapshot.getChainName());
                            continue;
                        }
                        if (now >= worker.getWakeupTime())
                        {
                            worker.getQueue().notifyOrCreateWorker(worker.getWakeupTime());
                            workerNode.unlinkFromChain(snapshot.getChainName());
                            continue;
                        }
                        if (minWakeUpTimestamp < 0)
                        {
                            minWakeUpTimestamp = worker.getWakeupTime();
                        }
                        else if (minWakeUpTimestamp > worker.getWakeupTime())
                        {
                            minWakeUpTimestamp = worker.getWakeupTime();
                        }
                    }
                    
                }
                finally
                {
                    snapshot.close();
                }
                
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while run SpooledQueueWorkerScheduler", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while run SpooledQueueWorkerScheduler", e);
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
                            long wait = DEFAULT_WAIT_TIME;
                            if (minWakeUpTimestamp > 0)
                            {
                                wait = minWakeUpTimestamp - System.currentTimeMillis();
                            }
                            if (wait > DEFAULT_WAIT_TIME)
                            {
                                wait = DEFAULT_WAIT_TIME;
                            }
                            if (wait > 0)
                            {
                                this.currentWait = wait + System.currentTimeMillis();
                                this.waitMonitor.wait(wait);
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
                log(LogService.LOG_ERROR, "Exception while run SpooledQueueWorkerScheduler", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while run SpooledQueueWorkerScheduler", e);
            }
        }
        final Snapshot<SpooledQueueWorker> snapshot = this.scheduledChain.createImmutableSnapshot(); // TODO clearAlll
        try
        {
            for (final Node<SpooledQueueWorker> workerNode : snapshot.nodeIterable())
            {
                workerNode.unlinkFromChain(snapshot.getChainName());
            }
        }
        finally
        {
            try
            {
                snapshot.close();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Error close snapshot", e);
            }
        }
        
    }
    
    public void stopScheduler()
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
                log(LogService.LOG_ERROR, "Exception while stop Spooled Queue Worker Scheduler", e);
            }
        }
    }
    
    private void log(final int logServiceLevel, final String logMessage, final Throwable e)
    {
        this.eventDispatcher.log(logServiceLevel, logMessage, e);
    }
    
}

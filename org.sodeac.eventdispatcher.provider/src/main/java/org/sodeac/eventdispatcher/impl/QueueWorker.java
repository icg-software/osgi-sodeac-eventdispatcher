/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 *
 * Contributors:
 *     Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.osgi.service.event.Event;
import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.EventDispatcherConstants;
import org.sodeac.eventdispatcher.api.IMetrics;
import org.sodeac.eventdispatcher.api.IOnFiredEvent;
import org.sodeac.eventdispatcher.api.IOnQueueAttach;
import org.sodeac.eventdispatcher.api.IOnQueueSignal;
import org.sodeac.eventdispatcher.api.IOnQueuedEvent;
import org.sodeac.eventdispatcher.api.IOnQueuedEventList;
import org.sodeac.eventdispatcher.api.IOnRemovedEvent;
import org.sodeac.eventdispatcher.api.IOnTaskDone;
import org.sodeac.eventdispatcher.api.IOnTaskError;
import org.sodeac.eventdispatcher.api.IOnTaskTimeout;
import org.sodeac.eventdispatcher.api.IPeriodicQueueTask;
import org.sodeac.eventdispatcher.api.IQueueEventResult;
import org.sodeac.eventdispatcher.api.IQueueService;
import org.sodeac.eventdispatcher.api.IQueueWorker;
import org.sodeac.eventdispatcher.api.IQueuedEvent;
import org.sodeac.eventdispatcher.api.ITaskControl.ExecutionTimestampSource;
import org.sodeac.eventdispatcher.api.ITimer;
import org.sodeac.eventdispatcher.impl.TaskControlImpl.PeriodicServiceTimestampPredicate;
import org.sodeac.multichainlist.Snapshot;

public class QueueWorker extends Thread
{
    public static final long DEFAULT_WAIT_TIME = 108 * 108 * 108 * 7;
    public static final long FREE_TIME = 108 + 27;
    public static final long RESCHEDULE_BUFFER_TIME = 27;
    public static final long DEFAULT_SHUTDOWN_TIME = 1080 * 54;

    private long spoolTimeStamp = 0;

    private QueueImpl eventQueue = null;
    private IQueueWorker workerWrapper = null;
    private volatile boolean go = true;
    protected volatile boolean isUpdateNotified = false;
    protected volatile boolean isSoftUpdated = false;
    private final Object waitMonitor = new Object();

    private List<TaskContainer> dueTaskList = null;

    private volatile Long currentTimeOutTimeStamp = null;
    private volatile TaskContainer currentRunningTask = null;
    private volatile long wakeUpTimeStamp = -1;
    private volatile boolean inFreeingArea = false;

    private QueueTaskContextImpl context = null;

    public QueueWorker(final QueueImpl impl)
    {
        super();
        this.eventQueue = impl;
        this.workerWrapper = new QueueWorkerWrapper(this);
        this.dueTaskList = new ArrayList<TaskContainer>();
        this.context = new QueueTaskContextImpl(this.dueTaskList);
        this.context.setQueue(this.eventQueue);
        super.setDaemon(true);
        super.setName(QueueWorker.class.getSimpleName() + " " + this.eventQueue.getId());
    }

    private void checkQueueAttach()
    {
        try
        {
            final Snapshot<IOnQueueAttach> onQueueAttachSnapshot = this.eventQueue.getOnQueueAttachList();
            if(onQueueAttachSnapshot == null)
            {
                return;
            }
            try
            {

                for (final IOnQueueAttach onQueueAttach : onQueueAttachSnapshot)
                {
                    try
                    {
                        onQueueAttach.onQueueAttach(this.eventQueue);
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "Exception on on-create() event controller", e);
                    }
                    catch (final Error e)
                    {
                        log(LogService.LOG_ERROR, "Exception on on-create() event controller", e);
                    }
                }
            }
            finally
            {
                onQueueAttachSnapshot.close();
            }
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "Exception while check queueAttach", e);
        }
        catch (final Error e)
        {
            log(LogService.LOG_ERROR, "Exception while check queueAttach", e);
        }
    }

    @SuppressWarnings("unchecked")
    @Override
    public void run()
    {
        final Set<IQueueEventResult> scheduledResultSet = new HashSet<IQueueEventResult>();
        org.sodeac.multichainlist.Snapshot<? extends IQueuedEvent> newEventsSnapshot;
        org.sodeac.multichainlist.Snapshot<? extends IQueuedEvent> removedEventsSnapshot;
        org.sodeac.multichainlist.Snapshot<Event> firedEventsSnapshot;
        while (this.go)
        {

            try
            {
                checkQueueAttach();
            }
            catch (final Exception ex) { }
            catch (final Error ex) { }

            try
            {
                synchronized (this.waitMonitor)
                {
                    this.isUpdateNotified = false;
                    this.isSoftUpdated = false;
                }

                this.eventQueue.closeWorkerSnapshots();
                newEventsSnapshot = this.eventQueue.getNewScheduledEventsSnaphot();
                try
                {
                    if((newEventsSnapshot != null) && (!newEventsSnapshot.isEmpty()))
                    {
                        try
                        {
                            checkQueueAttach();
                        }
                        catch (final Exception ex) { }
                        catch (final Error ex) { }

                        boolean singleProcess = false;
                        boolean listProcess = false;

                        scheduledResultSet.clear();
                        for (final IQueuedEvent event : newEventsSnapshot)
                        {
                            try
                            {
                                scheduledResultSet.add(event.getScheduleResultObject());
                            }
                            catch (final Exception ie) { }
                        }

                        for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                        {
                            if(conf.isImplementingIOnScheduleEvent())
                            {
                                singleProcess = true;
                            }
                            if(conf.isImplementingIOnScheduleEventList())
                            {
                                listProcess = true;
                            }
                        }
                        if(listProcess)
                        {

                            this.eventQueue.touchLastWorkerAction();
                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                            {
                                try
                                {
                                    if(this.go)
                                    {
                                        if(conf.isImplementingIOnScheduleEventList())
                                        {
                                            ((IOnQueuedEventList) conf.getQueueController()).onQueuedEventList(this.eventQueue, (org.sodeac.multichainlist.Snapshot<IQueuedEvent>) newEventsSnapshot);
                                        }
                                    }
                                }
                                catch (final Exception e)
                                {
                                    for (final IQueueEventResult scheduleResult : scheduledResultSet)
                                    {
                                        try
                                        {
                                            scheduleResult.addError(e);
                                        }
                                        catch (final Exception ie) { }
                                    }
                                }
                            }

                        }
                        if(singleProcess)
                        {
                            for (final QueuedEventImpl event : (org.sodeac.multichainlist.Snapshot<QueuedEventImpl>) newEventsSnapshot)
                            {
                                this.eventQueue.touchLastWorkerAction();
                                for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                {
                                    try
                                    {
                                        if(this.go)
                                        {
                                            if(conf.isImplementingIOnScheduleEvent())
                                            {
                                                ((IOnQueuedEvent) conf.getQueueController()).onQueuedEvent(event);
                                            }
                                        }
                                    }
                                    catch (final Exception e)
                                    {
                                        try
                                        {
                                            event.getScheduleResultObject().addError(e);
                                        }
                                        catch (final Exception ie) { }
                                    }
                                }
                            }
                        }
                        for (final IQueueEventResult scheduleResult : scheduledResultSet)
                        {
                            try
                            {
                                ((QueueEventResultImpl) scheduleResult).processPhaseIsFinished();
                            }
                            catch (final Exception ie) { }
                        }
                        for (final QueuedEventImpl event : (org.sodeac.multichainlist.Snapshot<QueuedEventImpl>) newEventsSnapshot)
                        {
                            try
                            {
                                event.setScheduleResultObject(null);
                            }
                            catch (final Exception e) { }
                        }
                    }
                }
                finally
                {
                    if(newEventsSnapshot != null)
                    {
                        try
                        {
                            newEventsSnapshot.close();
                        }
                        finally
                        {
                            newEventsSnapshot = null;
                        }
                        scheduledResultSet.clear();
                    }
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while process newScheduledList", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while process newScheduledList", e);
            }

            try
            {
                firedEventsSnapshot = this.eventQueue.getFiredEventsSnapshot();
                try
                {
                    if((firedEventsSnapshot != null) && (!firedEventsSnapshot.isEmpty()))
                    {

                        try
                        {
                            checkQueueAttach();
                        }
                        catch (final Exception ex) { }
                        catch (final Error ex) { }

                        for (final Event event : firedEventsSnapshot)
                        {
                            this.eventQueue.touchLastWorkerAction();
                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                            {
                                try
                                {
                                    if(this.go)
                                    {
                                        if(conf.isImplementingIOnFireEvent())
                                        {
                                            ((IOnFiredEvent) conf.getQueueController()).onFiredEvent(event, this.eventQueue);
                                        }
                                    }
                                }
                                catch (final Exception e) { }
                            }
                        }
                    }
                }
                finally
                {
                    if(firedEventsSnapshot != null)
                    {
                        try
                        {
                            firedEventsSnapshot.close();
                        }
                        finally
                        {
                            firedEventsSnapshot = null;
                        }
                    }
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while process firedEventList", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while process firedEventList", e);
            }

            try
            {
                removedEventsSnapshot = this.eventQueue.getRemovedEventsSnapshot();
                try
                {
                    if((removedEventsSnapshot != null) && (!removedEventsSnapshot.isEmpty()))
                    {

                        try
                        {
                            checkQueueAttach();
                        }
                        catch (final Exception ex) { }
                        catch (final Error ex) { }

                        for (final QueuedEventImpl event : (org.sodeac.multichainlist.Snapshot<QueuedEventImpl>) removedEventsSnapshot)
                        {
                            this.eventQueue.touchLastWorkerAction();
                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                            {
                                try
                                {
                                    if(this.go)
                                    {
                                        if(conf.isImplementingIOnRemoveEvent())
                                        {
                                            ((IOnRemovedEvent) conf.getQueueController()).onRemovedEvent(event);
                                        }
                                    }
                                }
                                catch (final Exception e) { }
                            }
                        }
                    }
                }
                finally
                {
                    if(removedEventsSnapshot != null)
                    {
                        try
                        {
                            removedEventsSnapshot.close();
                        }
                        finally
                        {
                            removedEventsSnapshot = null;
                        }
                    }
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while process removedEventList", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while process removedEventList", e);
            }

            try
            {
                final Snapshot<String> signalSnapshot = this.eventQueue.getSignalsSnapshot();
                try
                {
                    if((signalSnapshot != null) && (!signalSnapshot.isEmpty()))
                    {

                        try
                        {
                            checkQueueAttach();
                        }
                        catch (final Exception ex) { }
                        catch (final Error ex) { }

                        for (final String signal : signalSnapshot)
                        {
                            this.eventQueue.touchLastWorkerAction();
                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                            {
                                try
                                {
                                    if(this.go)
                                    {
                                        if(conf.isImplementingIOnQueueSignal())
                                        {
                                            ((IOnQueueSignal) conf.getQueueController()).onQueueSignal(this.eventQueue, signal);
                                        }
                                    }
                                }
                                catch (final Exception e)
                                {
                                    log(LogService.LOG_ERROR, "Exception while process signal", e);
                                }
                                catch (final Error e)
                                {
                                    log(LogService.LOG_ERROR, "Error while process signal", e);
                                }
                            }
                        }
                    }
                }
                finally
                {
                    if(signalSnapshot != null)
                    {
                        try
                        {
                            signalSnapshot.close();
                        }
                        catch (final Exception e) { }
                    }
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while process signalList", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while process signalList", e);
            }

            this.dueTaskList.clear();
            this.eventQueue.getDueTasks(this.dueTaskList);

            if(!this.dueTaskList.isEmpty())
            {

                try
                {
                    checkQueueAttach();
                }
                catch (final Exception ex) { }
                catch (final Error ex) { }

                this.eventQueue.touchLastWorkerAction();
                boolean taskTimeOut = false;
                for (final TaskContainer dueTask : this.dueTaskList)
                {
                    try
                    {
                        if(dueTask.getTaskControl().isDone())
                        {
                            continue;
                        }
                        if(this.go)
                        {
                            this.context.resetCurrentProcessedTaskList();

                            ITimer.Context timerContextTask = null;
                            ITimer.Context timerContextQueue = null;
                            try
                            {
                                taskTimeOut = ((dueTask.getTaskControl().getTimeout() > 0) || (dueTask.getTaskControl().getHeartbeatTimeout() > 0));
                                this.currentRunningTask = dueTask;
                                dueTask.getMetrics().setQualityValue(IMetrics.QUALITY_VALUE_LAST_HEARTBEAT, System.currentTimeMillis());

                                if(taskTimeOut)
                                {
                                    if(dueTask.getTaskControl().getTimeout() > 0)
                                    {
                                        this.currentTimeOutTimeStamp = System.currentTimeMillis() + dueTask.getTaskControl().getTimeout();
                                    }
                                    this.eventQueue.getEventDispatcher().registerTimeOut(this.eventQueue, dueTask);
                                }
                                if(dueTask.getTask() instanceof IPeriodicQueueTask)
                                {
                                    Long periodicRepetitionInterval = ((IPeriodicQueueTask) dueTask.getTask()).getPeriodicRepetitionInterval();
                                    if((periodicRepetitionInterval == null) || (periodicRepetitionInterval.longValue() < 1))
                                    {
                                        periodicRepetitionInterval = 1000L * 60L * 60L * 24L * 365L * 108L;
                                    }
                                    dueTask.getTaskControl().setExecutionTimeStamp
                                            (
                                                    System.currentTimeMillis() + periodicRepetitionInterval,
                                                    ExecutionTimestampSource.PERODIC,
                                                    PeriodicServiceTimestampPredicate.getInstance()
                                            );
                                    dueTask.getTaskControl().preRunPeriodicTask();
                                }
                                else if(dueTask.getTask() instanceof IQueueService)
                                {
                                    long periodicRepetitionInterval = -1L;

                                    try
                                    {
                                        if(dueTask.getPropertyBlock().getProperty(EventDispatcherConstants.PROPERTY_PERIODIC_REPETITION_INTERVAL) != null)
                                        {
                                            final Object pri = dueTask.getPropertyBlock().getProperty(EventDispatcherConstants.PROPERTY_PERIODIC_REPETITION_INTERVAL);
                                            if(pri instanceof String)
                                            {
                                                periodicRepetitionInterval = Long.parseLong(((String) pri).trim());
                                            }
                                            else if(pri instanceof Integer)
                                            {
                                                periodicRepetitionInterval = ((Integer) pri);
                                            }
                                            else
                                            {
                                                periodicRepetitionInterval = ((Long) pri);
                                            }
                                        }
                                    }
                                    catch (final Exception e) { }

                                    if(periodicRepetitionInterval < 1)
                                    {
                                        periodicRepetitionInterval = 1000L * 60L * 60L * 24L * 365L * 108L;
                                    }
                                    dueTask.getTaskControl().setExecutionTimeStamp
                                            (
                                                    System.currentTimeMillis() + periodicRepetitionInterval,
                                                    ExecutionTimestampSource.PERODIC,
                                                    PeriodicServiceTimestampPredicate.getInstance()
                                            );
                                    dueTask.getTaskControl().preRunPeriodicTask();
                                }
                                else
                                {
                                    dueTask.getTaskControl().preRun();
                                }

                                dueTask.getMetrics().setQualityValue(IMetrics.QUALITY_VALUE_STARTED_TIMESTAMP, System.currentTimeMillis());

                                if(dueTask.isNamedTask())
                                {
                                    timerContextTask = dueTask.getMetrics().timer(IMetrics.METRICS_RUN_TASK).time();
                                }

                                timerContextQueue = this.eventQueue.getMetrics().timer(IMetrics.METRICS_RUN_TASK).time();

                                this.context.setDueTask(dueTask);
                                dueTask.getTask().run(this.context);

                                dueTask.getMetrics().setQualityValue(IMetrics.QUALITY_VALUE_FINISHED_TIMESTAMP, System.currentTimeMillis());
                                dueTask.getPropertyBlock().setProperty(EventDispatcherConstants.PROPERTY_KEY_THROWED_EXCEPTION, null);

                                if(timerContextTask != null)
                                {
                                    timerContextTask.stop();
                                }
                                timerContextQueue.stop();

                                dueTask.getTaskControl().postRun();

                                this.currentTimeOutTimeStamp = null;
                                this.currentRunningTask = null;
                                if(taskTimeOut)
                                {
                                    try
                                    {
                                        this.eventQueue.getEventDispatcher().unregisterTimeOut(this.eventQueue, dueTask);
                                    }
                                    catch (final Exception e)
                                    {
                                        this.log(LogService.LOG_ERROR, "eventQueue.getEventDispatcher().unregisterTimeOut(this.eventQueue,dueTask)", e);
                                    }
                                }
                                if(!this.go)
                                {
                                    this.eventQueue.closeWorkerSnapshots();
                                    return;
                                }
                            }
                            catch (final Exception e)
                            {
                                final TaskContainer runningTask = this.currentRunningTask;
                                this.currentTimeOutTimeStamp = null;
                                this.currentRunningTask = null;

                                runningTask.getPropertyBlock().setProperty(EventDispatcherConstants.PROPERTY_KEY_THROWED_EXCEPTION, e);
                                log(LogService.LOG_ERROR, "Exception while process task " + dueTask.getTask(), e);
                                if(timerContextTask != null)
                                {
                                    try
                                    {
                                        timerContextTask.stop();
                                    }
                                    catch (final Exception e2) { }
                                }
                                if(timerContextQueue != null)
                                {
                                    try
                                    {
                                        timerContextQueue.stop();
                                    }
                                    catch (final Exception e2) { }
                                }

                                try
                                {
                                    if(dueTask.isNamedTask())
                                    {
                                        dueTask.getMetrics().meter(IMetrics.METRICS_RUN_TASK_ERROR).mark();
                                    }
                                    this.eventQueue.getMetrics().meter(IMetrics.METRICS_RUN_TASK_ERROR).mark();
                                }
                                catch (final Exception e2) { }

                                dueTask.getTaskControl().postRun();
                                if(taskTimeOut)
                                {
                                    this.eventQueue.getEventDispatcher().unregisterTimeOut(this.eventQueue, dueTask);
                                }

                                if(!(dueTask.getTask() instanceof IQueueService))
                                {
                                    dueTask.getTaskControl().setDone();
                                }

                                if(!this.go)
                                {
                                    this.eventQueue.closeWorkerSnapshots();
                                    return;
                                }

                                try
                                {
                                    for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                    {
                                        if(conf.isImplementingIOnTaskError())
                                        {
                                            try
                                            {
                                                ((IOnTaskError) conf.getQueueController()).onTaskError(this.eventQueue, dueTask.getTask(), e);
                                            }
                                            catch (final Exception ie)
                                            {
                                                log(LogService.LOG_ERROR, "Error while process onTaskError " + dueTask, ie);
                                            }
                                        }
                                    }
                                }
                                catch (final Exception ie)
                                {
                                    log(LogService.LOG_ERROR, "Error while process onTaskError " + dueTask, ie);
                                }

                            }
                            catch (final Error e)
                            {
                                final TaskContainer runningTask = this.currentRunningTask;
                                this.currentTimeOutTimeStamp = null;
                                this.currentRunningTask = null;

                                if(runningTask != null)
                                {
                                    runningTask.getPropertyBlock().setProperty(EventDispatcherConstants.PROPERTY_KEY_THROWED_EXCEPTION, new Exception(e.getMessage(), e));
                                }
                                log(LogService.LOG_ERROR, "Error while process task " + dueTask.getTask(), e);
                                if(timerContextTask != null)
                                {
                                    try
                                    {
                                        timerContextTask.stop();
                                    }
                                    catch (final Exception e2) { }
                                }
                                if(timerContextQueue != null)
                                {
                                    try
                                    {
                                        timerContextQueue.stop();
                                    }
                                    catch (final Exception e2) { }
                                }

                                try
                                {
                                    if(dueTask.isNamedTask())
                                    {
                                        dueTask.getMetrics().meter(IMetrics.METRICS_RUN_TASK_ERROR).mark();
                                    }
                                    this.eventQueue.getMetrics().meter(IMetrics.METRICS_RUN_TASK_ERROR).mark();
                                }
                                catch (final Exception e2) { }

                                dueTask.getTaskControl().postRun();
                                if(taskTimeOut)
                                {
                                    this.eventQueue.getEventDispatcher().unregisterTimeOut(this.eventQueue, dueTask);
                                }

                                if(!(dueTask.getTask() instanceof IQueueService))
                                {
                                    dueTask.getTaskControl().setDone();
                                }

                                try
                                {
                                    for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                    {
                                        if(conf.isImplementingIOnTaskError())
                                        {
                                            try
                                            {
                                                ((IOnTaskError) conf.getQueueController()).onTaskError(this.eventQueue, dueTask.getTask(), e);
                                            }
                                            catch (final Exception ie)
                                            {
                                                log(LogService.LOG_ERROR, "Error while process onTaskError " + dueTask, ie);
                                            }
                                        }
                                    }
                                }
                                catch (final Exception ie)
                                {
                                    log(LogService.LOG_ERROR, "Error while process onTaskError " + dueTask, ie);
                                }

                                throw e;
                            }

                            this.currentTimeOutTimeStamp = null;
                            this.currentRunningTask = null;

                            if(!this.go)
                            {
                                this.eventQueue.closeWorkerSnapshots();
                                return;
                            }

                            try
                            {
                                firedEventsSnapshot = this.eventQueue.getFiredEventsSnapshot();
                                try
                                {
                                    if((firedEventsSnapshot != null) && (!firedEventsSnapshot.isEmpty()))
                                    {

                                        try
                                        {
                                            checkQueueAttach();
                                        }
                                        catch (final Exception ex) { }
                                        catch (final Error ex) { }

                                        for (final Event event : firedEventsSnapshot)
                                        {
                                            this.eventQueue.touchLastWorkerAction();
                                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                            {
                                                try
                                                {
                                                    if(this.go)
                                                    {
                                                        if(conf.isImplementingIOnFireEvent())
                                                        {
                                                            ((IOnFiredEvent) conf.getQueueController()).onFiredEvent(event, this.eventQueue);
                                                        }
                                                    }
                                                }
                                                catch (final Exception e) { }
                                            }
                                        }
                                    }
                                }
                                finally
                                {
                                    if(firedEventsSnapshot != null)
                                    {
                                        try
                                        {
                                            firedEventsSnapshot.close();
                                        }
                                        finally
                                        {
                                            firedEventsSnapshot = null;
                                        }
                                    }
                                }
                            }
                            catch (final Exception e)
                            {
                                log(LogService.LOG_ERROR, "Exception while process firedEventList", e);
                            }
                            catch (final Error e)
                            {
                                log(LogService.LOG_ERROR, "Error while process firedEventList", e);
                            }

                            try
                            {
                                removedEventsSnapshot = this.eventQueue.getRemovedEventsSnapshot();
                                try
                                {
                                    if((removedEventsSnapshot != null) && (!removedEventsSnapshot.isEmpty()))
                                    {

                                        try
                                        {
                                            checkQueueAttach();
                                        }
                                        catch (final Exception ex) { }
                                        catch (final Error ex) { }

                                        for (final QueuedEventImpl event : (org.sodeac.multichainlist.Snapshot<QueuedEventImpl>) removedEventsSnapshot)
                                        {
                                            this.eventQueue.touchLastWorkerAction();
                                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                            {
                                                try
                                                {
                                                    if(this.go)
                                                    {
                                                        if(conf.isImplementingIOnRemoveEvent())
                                                        {
                                                            ((IOnRemovedEvent) conf.getQueueController()).onRemovedEvent(event);
                                                        }
                                                    }
                                                }
                                                catch (final Exception e) { }
                                            }
                                        }
                                    }
                                }
                                finally
                                {
                                    if(removedEventsSnapshot != null)
                                    {
                                        try
                                        {
                                            removedEventsSnapshot.close();
                                        }
                                        finally
                                        {
                                            removedEventsSnapshot = null;
                                        }
                                    }
                                }
                            }
                            catch (final Exception e)
                            {
                                log(LogService.LOG_ERROR, "Exception while process removedEventList", e);
                            }
                            catch (final Error e)
                            {
                                log(LogService.LOG_ERROR, "Error while process removedEventList", e);
                            }

                            try
                            {
                                final Snapshot<String> signalSnapshot = this.eventQueue.getSignalsSnapshot();
                                try
                                {
                                    if((signalSnapshot != null) && (!signalSnapshot.isEmpty()))
                                    {

                                        try
                                        {
                                            checkQueueAttach();
                                        }
                                        catch (final Exception ex) { }
                                        catch (final Error ex) { }

                                        for (final String signal : signalSnapshot)
                                        {
                                            this.eventQueue.touchLastWorkerAction();
                                            for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                            {
                                                try
                                                {
                                                    if(this.go)
                                                    {
                                                        if(conf.isImplementingIOnQueueSignal())
                                                        {
                                                            ((IOnQueueSignal) conf.getQueueController()).onQueueSignal(this.eventQueue, signal);
                                                        }
                                                    }
                                                }
                                                catch (final Exception e)
                                                {
                                                    log(LogService.LOG_ERROR, "Exception while process signal", e);
                                                }
                                                catch (final Error e)
                                                {
                                                    log(LogService.LOG_ERROR, "Error while process signal", e);
                                                }
                                            }
                                        }
                                    }
                                }
                                finally
                                {
                                    if(signalSnapshot != null)
                                    {
                                        try
                                        {
                                            signalSnapshot.close();
                                        }
                                        catch (final Exception e) { }
                                    }
                                }
                            }
                            catch (final Exception e)
                            {
                                log(LogService.LOG_ERROR, "Exception while process signalList", e);
                            }
                            catch (final Error e)
                            {
                                log(LogService.LOG_ERROR, "Error while process signalList", e);
                            }

                            if(dueTask.getTaskControl().isDone())
                            {
                                for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
                                {
                                    try
                                    {
                                        if(this.go)
                                        {
                                            if(conf.isImplementingIOnTaskDone())
                                            {
                                                ((IOnTaskDone) conf.getQueueController()).onTaskDone(this.eventQueue, dueTask.getTask());
                                            }
                                        }
                                    }
                                    catch (final Exception e) { }
                                }
                            }
                        }
                    }
                    catch (final Exception e)
                    {
                        try
                        {
                            if(!(dueTask.getTask() instanceof IQueueService))
                            {
                                dueTask.getTaskControl().setDone();
                            }
                        }
                        catch (final Exception ie) { }
                        log(LogService.LOG_ERROR, "Error while process currentProcessedTaskList", e);
                    }

                }
            }

            this.eventQueue.cleanDoneTasks();
            this.eventQueue.closeWorkerSnapshots();

            try
            {
                boolean shutdownWorker = false;
                if(System.currentTimeMillis() > (this.eventQueue.getLastWorkerAction() + DEFAULT_SHUTDOWN_TIME))
                {
                    this.inFreeingArea = true;
                    shutdownWorker = this.eventQueue.checkWorkerShutdown(this);
                    if(!shutdownWorker)
                    {
                        this.inFreeingArea = false;
                    }
                }

                if(shutdownWorker)
                {
                    synchronized (this.waitMonitor)
                    {
                        while ((this.eventQueue == null) && (this.go))
                        {
                            try
                            {
                                this.wakeUpTimeStamp = System.currentTimeMillis() + DEFAULT_WAIT_TIME;
                                this.waitMonitor.wait(DEFAULT_WAIT_TIME);
                            }
                            catch (final InterruptedException e)
                            {
                                this.go = false;
                                // InterruptedException clears the interrupt flag; re-set it so callers can see the interrupt
                                Thread.currentThread().interrupt();
                                break;
                            }
                            finally
                            {
                                this.wakeUpTimeStamp = -1;
                            }
                        }

                        this.inFreeingArea = false;

                        if(!this.go)
                        {
                            return;
                        }

                        this.eventQueue.touchLastWorkerAction();

                        continue;
                    }
                }

                try
                {
                    checkQueueAttach();
                }
                catch (final Exception ex) { }
                catch (final Error ex) { }

                synchronized (this.waitMonitor)
                {
                    if(this.go)
                    {
                        this.wakeUpTimeStamp = -1;

                        if(this.isUpdateNotified)
                        {
                            this.isUpdateNotified = false;
                            continue;
                        }

                        long nextRunTimeStamp = System.currentTimeMillis() + DEFAULT_WAIT_TIME;
                        try
                        {
                            nextRunTimeStamp = this.eventQueue.getNextRun();
                        }
                        catch (final Exception e)
                        {
                            log(LogService.LOG_ERROR, "Error while recalc next runtime again", e);
                        }
                        long waitTime = nextRunTimeStamp - System.currentTimeMillis();
                        if(waitTime > DEFAULT_WAIT_TIME)
                        {
                            waitTime = DEFAULT_WAIT_TIME;
                        }
                        if(waitTime > 0)
                        {
                            boolean freeWorker = false;
                            if(!this.isSoftUpdated)
                            {
                                this.inFreeingArea = true;
                                if(waitTime >= FREE_TIME)
                                {
                                    freeWorker = this.eventQueue.checkFreeWorker(this, nextRunTimeStamp);
                                }
                            }
                            if(freeWorker)
                            {
                                while ((this.eventQueue == null) && (this.go))
                                {
                                    try
                                    {
                                        this.wakeUpTimeStamp = System.currentTimeMillis() + DEFAULT_WAIT_TIME;
                                        this.waitMonitor.wait(DEFAULT_WAIT_TIME);
                                    }
                                    catch (final InterruptedException e)
                                    {
                                        this.go = false;
                                        // InterruptedException clears the interrupt flag; re-set it so callers can see the interrupt
                                        Thread.currentThread().interrupt();
                                        break;
                                    }
                                    finally
                                    {
                                        this.wakeUpTimeStamp = -1;
                                    }
                                }

                                this.inFreeingArea = false;

                            }
                            else
                            {
                                this.inFreeingArea = false;
                                try
                                {
                                    this.wakeUpTimeStamp = System.currentTimeMillis() + waitTime;
                                    this.waitMonitor.wait(waitTime);

                                }
                                catch (final InterruptedException e)
                                {
                                    this.go = false;
                                    // InterruptedException clears the interrupt flag; re-set it so callers can see the interrupt
                                    Thread.currentThread().interrupt();
                                }
                                finally
                                {
                                    this.wakeUpTimeStamp = -1;
                                }
                            }
                        }
                    }
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception while run QueueWorker", e);
            }
            catch (final Error e)
            {
                log(LogService.LOG_ERROR, "Error while run QueueWorker", e);
                throw e;
            }
        }
    }

    public boolean checkTimeOut(final AtomicBoolean stop)
    {
        final TaskContainer timeOutTask = this.currentRunningTask;
        if(timeOutTask == null)
        {
            return false;
        }

        // HeartBeat TimeOut

        boolean heartBeatTimeout = false;
        if(timeOutTask.getTaskControl().getHeartbeatTimeout() > 0)
        {
            try
            {
                final long lastHeartBeat = (Long) timeOutTask.getMetrics().getQualityValue(IMetrics.QUALITY_VALUE_LAST_HEARTBEAT);
                if(lastHeartBeat > 0)
                {
                    if((lastHeartBeat + timeOutTask.getTaskControl().getHeartbeatTimeout()) <= System.currentTimeMillis())
                    {
                        heartBeatTimeout = true;
                    }
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Error while check heartbeat timeout", e);
            }
        }

        if(!heartBeatTimeout)
        {
            // Task TimeOut

            final Long timeOut = this.currentTimeOutTimeStamp;
            if(timeOut == null)
            {
                return false;
            }

            // check timeOut and timeOutTask again to prevent working with values don't match

            if(timeOutTask != this.currentRunningTask)
            {
                return false;
            }

            if(timeOut != this.currentTimeOutTimeStamp)
            {
                return false;
            }

            if(timeOut.longValue() > System.currentTimeMillis())
            {
                return false;
            }
        }

        this.go = false;

        try
        {
            if(timeOutTask.getTask() instanceof IQueueService)
            {
                timeOutTask.getTaskControl().timeOutService();
            }
            else
            {
                timeOutTask.getTaskControl().timeout();
            }
        }
        catch (final Exception e) { }

        for (final ControllerContainer conf : this.eventQueue.getConfigurationList())
        {
            try
            {
                if(conf.getQueueController() instanceof IOnTaskTimeout)
                {
                    ((EventDispatcherImpl) this.eventQueue.getDispatcher()).executeOnTaskTimeOut((IOnTaskTimeout) conf.getQueueController(), this.eventQueue, timeOutTask.getTask());
                }
            }
            catch (final Exception e) { }
        }

        if(timeOutTask.getTaskControl().getStopOnTimeoutFlag())
        {
            if(Thread.currentThread() != this)
            {
                try
                {
                    stop.set(true);
                    ((EventDispatcherImpl) this.eventQueue.getDispatcher()).executeOnTaskStopExecuter(this, timeOutTask.getTask());
                }
                catch (final Exception e) { }

            }
            else
            {
                log(LogService.LOG_WARNING, "worker not stopped: checkTimeout invoke by self", null);
            }
        }

        return true;
    }

    public void notifySoftUpdate()
    { // FIXME: also synchronized(this.waitMonitor) ???
        this.isUpdateNotified = true;
        this.isSoftUpdated = true;
    }

    public void notifyUpdate(final long newRuntimeStamp)
    {
        synchronized (this.waitMonitor)
        {
            this.isUpdateNotified = true;
            this.isSoftUpdated = false;
            if(this.wakeUpTimeStamp > 0) // waits for new run
            {
                if(newRuntimeStamp <= System.currentTimeMillis()
                   || this.wakeUpTimeStamp >= newRuntimeStamp)
                {
                    this.waitMonitor.notifyAll();
                }
            }
        }
    }

    public void notifyUpdate()
    {
        synchronized (this.waitMonitor)
        {
            this.isUpdateNotified = true;
            this.isSoftUpdated = false;

            this.waitMonitor.notifyAll();
        }
    }

    public void softStopWorker()
    {
        this.go = false;
    }

    public void stopWorker()
    {
        this.go = false;
        // interrupt this Thread
        this.interrupt();
        synchronized (this.waitMonitor) { this.waitMonitor.notifyAll(); }
    }

    public QueueImpl getEventQueue()
    {
        return this.eventQueue;
    }

    protected boolean setEventQueue(final QueueImpl eventQueue)
    {
        if(!this.go)
        {
            return false;
        }

        if((eventQueue != null) && (this.eventQueue != null))
        {
            return false;
        }

        if(!this.inFreeingArea)
        {
            return false;
        }

        this.eventQueue = eventQueue;
        this.context.setQueue(this.eventQueue);
        if(this.eventQueue == null)
        {
            super.setName(QueueWorker.class.getSimpleName() + " IDLE");
        }
        else
        {
            super.setName(QueueWorker.class.getSimpleName() + " " + this.eventQueue.getId());
        }

        return true;
    }

    private void log(final int logServiceLevel, final String logMessage, final Throwable e)
    {
        if(this.eventQueue != null)
        {
            this.eventQueue.log(logServiceLevel, logMessage, e);
        }
        else
        {
            if(logServiceLevel == LogService.LOG_ERROR)
            {
                System.err.println(logMessage);
            }
            if(e != null)
            {
                e.printStackTrace();
            }
        }
    }

    public TaskContainer getCurrentRunningTask()
    {
        return this.currentRunningTask;
    }

    public boolean isGo()
    {
        return this.go;
    }

    public long getSpoolTimeStamp()
    {
        return this.spoolTimeStamp;
    }

    public void setSpoolTimeStamp(final long spoolTimeStamp)
    {
        this.spoolTimeStamp = spoolTimeStamp;
    }

    public IQueueWorker getWorkerWrapper()
    {
        return this.workerWrapper;
    }
}

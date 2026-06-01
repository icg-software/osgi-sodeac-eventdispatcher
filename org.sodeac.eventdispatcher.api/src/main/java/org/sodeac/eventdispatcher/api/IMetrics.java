/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.api;

/**
 * metric-handler to read or feed metrics for {@link IEventDispatcher},
 * {@link IQueue} and {@link IQueueTask}
 *
 * @author Sebastian Palarus
 */
public interface IMetrics
{
    String QUALITY_VALUE_CREATED = "QUALITY_VALUE_CREATED";
    
    String QUALITY_VALUE_STARTED_TIMESTAMP = "QUALITY_VALUE_STARTED_TIMESTAMP";
    String QUALITY_VALUE_FINISHED_TIMESTAMP = "QUALITY_VALUE_FINISHED_TIMESTAMP";
    String QUALITY_VALUE_LAST_HEARTBEAT = "QUALITY_VALUE_LAST_HEARTBEAT";
    String QUALITY_VALUE_LAST_SEND_EVENT = "QUALITY_VALUE_LAST_SEND_EVENT";
    String QUALITY_VALUE_LAST_POST_EVENT = "QUALITY_VALUE_LAST_POST_EVENT";
    
    String POSTFIX_COUNTER = "Counter";
    String POSTFIX_GAUGE = "Gauge";
    String POSTFIX_HISTORGRAM = "Histogram";
    String POSTFIX_METER = "Meter";
    String POSTFIX_TIMER = "Timer";
    
    String METRICS_CREATE = "Create";
    String METRICS_DISPOSE = "Dispose";
    String METRICS_MATCH_CHECK = "MatchCheck";
    
    String METRICS_QUEUE = "Queue";
    String METRICS_SCOPE = "Scope";
    String METRICS_EVENT_CONTROLLER = "EventController";
    String METRICS_SERVICE = "Service";
    String METRICS_ON_CONFIGURATION_MODIFY = "OnConfigurationModify";
    
    String METRICS_RUN_TASK = "Run";
    String METRICS_RUN_TASK_ERROR = "ErrorRun";
    String METRICS_SCHEDULE_EVENT = "ScheduleEvent";
    String METRICS_SIGNAL = "Signal";
    
    String GAUGE_TASK_CREATED = "TaskCreated";
    String GAUGE_TASK_STARTED = "TaskStarted";
    String GAUGE_TASK_FINISHED = "TaskFinished";
    String GAUGE_TASK_LAST_HEARTBEAT = "LastHeartbeat";
    String GAUGE_LAST_SEND_EVENT = "LastSendEvent";
    String GAUGE_LAST_POST_EVENT = "LastPostEvent";
    
    String GAUGE_SIZE_EVENTQUEUE = "SizeEventQueue";
    String GAUGE_SIZE_NEW_EVENTQUEUE = "SizeNewEventQueue";
    String GAUGE_SIZE_REMOVED_EVENTQUEUE = "SizeRemovedEvents";
    String GAUGE_SIZE_FIRE_EVENTQUEUE = "SizeFireEvents";
    
    String METRICS_SEND_EVENT = "SendEvent";
    String METRICS_POST_EVENT = "PostEvent";
    
    /**
     * getter for registered quality-value with associated {@code key}.
     * Quality-values acts as database for gauges.
     *
     * @param key the key whose associated quality-value is to be returned
     *
     * @return the quality with specified key, or null if property does not exists
     */
    Object getQualityValue(String key);
    
    /**
     * register a quality-value {@code value} with associated
     * {@code key}.Quality-values acts as database for gauges.
     *
     * @param key   key with which the specified quality is to be associated
     * @param value quality to be associated with the specified key
     *
     * @return previews quality-value registered with {@code key}, or null
     */
    Object setQualityValue(String key, Object value);
    
    /**
     * remove quality-value with associated {@code key}
     *
     * @param key key the key whose associated quality-value is to be removed
     *
     * @return the removed quality-value with specified key, or null if
     * quality-value does not exists
     */
    Object removeQualityValue(String key);
    
    /**
     * Returns the {@link IGauge} of this metric-object registered under
     * {@code names}
     *
     * @param type  the type of {@link IGauge}
     * @param names registration names of {@link IGauge}
     *
     * @return {@link IGauge} with type {@code type} registered under {@code names},
     * or null
     */
    <T> IGauge<T> getGauge(Class<T> type, String... names);
    
    /**
     * register {@link IGauge} under {@code names}
     *
     * @param gauge implementation of {@link IGauge} to register
     * @param names registration names
     *
     * @return registered {@link IGauge}
     */
    IGauge<?> registerGauge(IGauge<?> gauge, String... names);
    
    /**
     * return the {@link IMeter} registered under {@code names}. If {@link IMeter}
     * is not registered, a new {@link IMeter} is created and registered before
     * returns
     *
     * @param names registration names of {@link IMeter}
     *
     * @return {@link IMeter} registered under {@code names}
     */
    IMeter meter(String... names);
    
    /**
     * return the {@link ITimer} registered under {@code names}. If {@link ITimer}
     * is not registered, a new {@link ITimer} is created and registered before
     * returns
     *
     * @param names registration names of {@link ITimer}
     *
     * @return {@link ITimer} registered under {@code names}
     */
    ITimer timer(String... names);
    
    /**
     * return the {@link ICounter} registered under {@code names}. If
     * {@link ICounter} is not registered, a new {@link ICounter} is created and
     * registered before returns
     *
     * @param names registration names of {@link ICounter}
     *
     * @return {@link ICounter} registered under {@code names}
     */
    ICounter counter(String... names);
    
    /**
     * return the {@link IHistogram} registered under {@code names}. If
     * {@link IHistogram} is not registered, a new {@link IHistogram} is created and
     * registered before returns
     *
     * @param names registration names of {@link IHistogram}
     *
     * @return {@link IHistogram} registered under {@code names}
     */
    IHistogram histogram(String... names);
    
    /**
     * return common metric key
     *
     * @param dispatcherId id of dispatcher or null
     * @param queueId      id of queue or null
     * @param taskId       id of task or null
     * @param postfix      Counter/Gauge/Histogram/Meter/Timer
     * @param names        registration name of metric object
     *
     * @return common metric key
     */
    static String metricName(final String dispatcherId, final String queueId, final String taskId, final String postfix, final String... names)
    {
        final StringBuilder builder = new StringBuilder();
        
        builder.append(IEventDispatcher.class.getName());
        builder.append("." + dispatcherId);
        
        if ((queueId != null) && (!queueId.isEmpty()))
        {
            builder.append(IQueue.class.getSimpleName());
            builder.append("." + queueId);
            
            if ((taskId != null) && (!taskId.isEmpty()))
            {
                builder.append(IQueueTask.class.getSimpleName());
                builder.append("." + taskId);
            }
        }
        else
        {
            
        }
        
        if (names != null)
        {
            for (final String name : names)
            {
                if (name == null)
                {
                    continue;
                }
                if (name.isEmpty())
                {
                    continue;
                }
                builder.append("." + name);
            }
        }
        
        if ((postfix != null) && (!postfix.isEmpty()))
        {
            builder.append("." + postfix);
        }
        
        return builder.toString();
    }
}

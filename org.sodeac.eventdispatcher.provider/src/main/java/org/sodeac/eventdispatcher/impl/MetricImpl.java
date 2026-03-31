/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.SortedMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock;

import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.ICounter;
import org.sodeac.eventdispatcher.api.IGauge;
import org.sodeac.eventdispatcher.api.IHistogram;
import org.sodeac.eventdispatcher.api.IMeter;
import org.sodeac.eventdispatcher.api.IMetrics;
import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.ITimer;
import org.sodeac.eventdispatcher.extension.api.IEventDispatcherExtension;
import org.sodeac.eventdispatcher.extension.api.IExtensibleGauge;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMetrics;

import com.codahale.metrics.Gauge;
import com.codahale.metrics.MetricRegistry;

public class MetricImpl implements IMetrics, IExtensibleMetrics
{
    public MetricImpl(final QueueImpl queue, final IPropertyBlock qualityValues, final String taskId, final boolean enabled)
    {
        super();
        this.queue = queue;
        this.enabled = enabled;
        this.dispatcher = queue.getEventDispatcher();
        this.gaugeIndex = new HashMap<String, IGauge<?>>();
        this.meterIndex = new HashMap<String, IMeter>();
        this.timerIndex = new HashMap<String, ITimer>();
        this.counterIndex = new HashMap<String, ICounter>();
        this.histogramIndex = new HashMap<String, IHistogram>();
        this.qualityValues = qualityValues;
        this.taskId = taskId;
        
        this.metricsLock = new ReentrantReadWriteLock(true);
        this.metricsReadLock = this.metricsLock.readLock();
        this.metricsWriteLock = this.metricsLock.writeLock();
    }
    
    public MetricImpl(final EventDispatcherImpl dispatcher, final IPropertyBlock qualityValues, final boolean enabled)
    {
        super();
        this.queue = null;
        this.enabled = enabled;
        this.dispatcher = dispatcher;
        this.gaugeIndex = new HashMap<String, IGauge<?>>();
        this.meterIndex = new HashMap<String, IMeter>();
        this.timerIndex = new HashMap<String, ITimer>();
        this.counterIndex = new HashMap<String, ICounter>();
        this.histogramIndex = new HashMap<String, IHistogram>();
        this.qualityValues = qualityValues;
        this.taskId = null;
        
        this.metricsLock = new ReentrantReadWriteLock(true);
        this.metricsReadLock = this.metricsLock.readLock();
        this.metricsWriteLock = this.metricsLock.writeLock();
    }
    
    private String taskId = null;
    private QueueImpl queue = null;
    private boolean enabled = true;
    private EventDispatcherImpl dispatcher = null;
    private IPropertyBlock qualityValues = null;
    private Map<String, IGauge<?>> gaugeIndex = null;
    private Map<String, IMeter> meterIndex = null;
    private Map<String, ITimer> timerIndex = null;
    private Map<String, ICounter> counterIndex = null;
    private Map<String, IHistogram> histogramIndex = null;
    private final ReentrantReadWriteLock metricsLock;
    private final ReadLock metricsReadLock;
    private final WriteLock metricsWriteLock;
    
    private volatile MeterImpl disabledMeter = null;
    private volatile TimerImpl disabledTimer = null;
    private volatile CounterImpl disabledCounter = null;
    private volatile HistogramImpl disabledHistogram = null;
    
    @Override
    public boolean isEnabled()
    {
        return this.enabled;
    }
    
    @Override
    public String getTaskId()
    {
        return this.taskId;
    }
    
    @Override
    public QueueImpl getQueue()
    {
        return this.queue;
    }
    
    public EventDispatcherImpl getDispatcher()
    {
        return this.dispatcher;
    }
    
    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Override
    public <T> IGauge<T> getGauge(final Class<T> type, final String... names)
    {
        final String key = IMetrics.metricName(this.dispatcher.getId(), this.queue == null ? null : this.queue.getId(), this.taskId, POSTFIX_GAUGE, names);
        
        try
        {
            this.metricsReadLock.lock();
            final IGauge gauge = this.gaugeIndex.get(key);
            if (gauge != null)
            {
                return gauge;
            }
        }
        finally
        {
            this.metricsReadLock.unlock();
        }
        
        if (!this.enabled)
        {
            return null;
        }
        
        final SortedMap<String, Gauge> matches = this.dispatcher.getMetricRegistry().getGauges(new MetricFilterByName(key));
        
        if (matches.isEmpty())
        {
            return null;
        }
        final Gauge chgauge = matches.get(key);
        if (chgauge == null)
        {
            return null;
        }
        
        IGauge gauge = null;
        if (chgauge instanceof IGauge<?>)
        {
            try
            {
                this.metricsWriteLock.lock();
                gauge = this.gaugeIndex.get(key);
                if (gauge != null)
                {
                    return gauge;
                }
                
                this.gaugeIndex.put(key, (IGauge<T>) chgauge);
                return (IGauge<T>) chgauge;
            }
            finally
            {
                this.metricsWriteLock.unlock();
            }
        }
        
        try
        {
            this.metricsWriteLock.lock();
            gauge = this.gaugeIndex.get(key);
            if (gauge != null)
            {
                return gauge;
            }
            
            this.gaugeIndex.put(key, (IGauge<T>) new CodahaleGaugeWrapper(chgauge, key, names2name(names), this));
            return (IGauge<T>) this.gaugeIndex.get(key);
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
        
    }
    
    @Override
    public IGauge<?> registerGauge(IGauge<?> gauge, final String... names)
    {
        final String key = IMetrics.metricName(this.dispatcher.getId(), this.queue == null ? null : this.queue.getId(), this.taskId, POSTFIX_GAUGE, names);
        try
        {
            this.metricsWriteLock.lock();
            
            if (!(gauge instanceof Gauge))
            {
                gauge = new SodeacGaugeWrapper<>(gauge, key, names2name(names), this);
            }
            
            if (this.enabled)
            {
                if (!(gauge instanceof IExtensibleGauge))
                {
                    gauge = new SodeacGaugeWrapper<>(gauge, key, names2name(names), this);
                }
                
                try
                {
                    this.dispatcher.getMetricRegistry().register(key, (Gauge<?>) gauge);
                }
                catch (final Exception e)
                {
                    this.dispatcher.getMetricRegistry().remove(key);
                    this.dispatcher.getMetricRegistry().register(key, (Gauge<?>) gauge);
                }
                
                for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                {
                    try
                    {
                        extension.registerGauge(this.dispatcher, (IExtensibleGauge<?>) gauge);
                    }
                    catch (final Exception e)
                    {
                        this.dispatcher.log(LogService.LOG_ERROR, "Exception while register gauge", e);
                    }
                }
            }
            this.gaugeIndex.put(key, gauge);
            
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
        
        return gauge;
        
    }
    
    @Override
    public Object getQualityValue(final String key)
    {
        return this.qualityValues.getProperty(key);
    }
    
    @Override
    public Object setQualityValue(final String key, final Object value)
    {
        return this.qualityValues.setProperty(key, value);
    }
    
    @Override
    public Object removeQualityValue(final String key)
    {
        return this.qualityValues.removeProperty(key);
    }
    
    public void enable()
    {
        try
        {
            this.metricsWriteLock.lock();
            if (this.enabled)
            {
                return;
            }
            
            this.enabled = true;
            
            for (final Entry<String, IGauge<?>> entry : this.gaugeIndex.entrySet())
            {
                try
                {
                    this.dispatcher.getMetricRegistry().register(entry.getKey(), (Gauge<?>) entry.getValue());
                }
                catch (final Exception e)
                {
                    this.dispatcher.getMetricRegistry().remove(entry.getKey());
                    this.dispatcher.getMetricRegistry().register(entry.getKey(), (Gauge<?>) entry.getValue());
                }
            }
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
        
        for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
        {
            try
            {
                registerOnExtension(extension);
            }
            catch (final Exception e)
            {
                this.dispatcher.log(LogService.LOG_ERROR, "Exception while register metrics", e);
            }
        }
        
    }
    
    public void disable()
    {
        try
        {
            this.metricsWriteLock.lock();
            if (!this.enabled)
            {
                return;
            }
            
            this.enabled = false;
            
            final MetricRegistry metricRegistry = this.dispatcher.getMetricRegistry();
            
            for (final Entry<String, IMeter> entry : this.meterIndex.entrySet())
            {
                for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                {
                    try
                    {
                        extension.unregisterMeter(this.dispatcher, (MeterImpl) entry.getValue());
                    }
                    catch (final Exception e)
                    {
                        this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister meter", e);
                    }
                }
                metricRegistry.remove(entry.getKey());
            }
            this.meterIndex.clear();
            
            for (final Entry<String, ITimer> entry : this.timerIndex.entrySet())
            {
                for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                {
                    try
                    {
                        extension.unregisterTimer(this.dispatcher, (TimerImpl) entry.getValue());
                    }
                    catch (final Exception e)
                    {
                        this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister timer", e);
                    }
                }
                metricRegistry.remove(entry.getKey());
            }
            this.timerIndex.clear();
            
            for (final Entry<String, ICounter> entry : this.counterIndex.entrySet())
            {
                for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                {
                    try
                    {
                        extension.unregisterCounter(this.dispatcher, (CounterImpl) entry.getValue());
                    }
                    catch (final Exception e)
                    {
                        this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister counter", e);
                    }
                }
                metricRegistry.remove(entry.getKey());
            }
            this.counterIndex.clear();
            
            for (final Entry<String, IHistogram> entry : this.histogramIndex.entrySet())
            {
                for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                {
                    try
                    {
                        extension.unregisterHistogram(this.dispatcher, (HistogramImpl) entry.getValue());
                    }
                    catch (final Exception e)
                    {
                        this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister histogram", e);
                    }
                }
                metricRegistry.remove(entry.getKey());
            }
            this.histogramIndex.clear();
            
            for (final Entry<String, IGauge<?>> entry : this.gaugeIndex.entrySet())
            {
                if (entry.getValue() instanceof IExtensibleGauge<?>)
                {
                    for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                    {
                        try
                        {
                            extension.unregisterGauge(this.dispatcher, (IExtensibleGauge<?>) entry.getValue());
                        }
                        catch (final Exception e)
                        {
                            this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister gauge", e);
                        }
                    }
                }
                metricRegistry.remove(entry.getKey());
            }
            // keep Gauges
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
    }
    
    public void dispose()
    {
        this.enabled = false;
        try
        {
            this.metricsWriteLock.lock();
            
            final MetricRegistry metricRegistry = this.dispatcher.getMetricRegistry();
            
            if (this.meterIndex != null)
            {
                for (final Entry<String, IMeter> entry : this.meterIndex.entrySet())
                {
                    for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                    {
                        try
                        {
                            extension.unregisterMeter(this.dispatcher, (MeterImpl) entry.getValue());
                        }
                        catch (final Exception e)
                        {
                            this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister meter", e);
                        }
                    }
                    metricRegistry.remove(entry.getKey());
                }
                this.meterIndex.clear();
            }
            
            if (this.timerIndex != null)
            {
                for (final Entry<String, ITimer> entry : this.timerIndex.entrySet())
                {
                    for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                    {
                        try
                        {
                            extension.unregisterTimer(this.dispatcher, (TimerImpl) entry.getValue());
                        }
                        catch (final Exception e)
                        {
                            this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister timer", e);
                        }
                    }
                    metricRegistry.remove(entry.getKey());
                }
                this.timerIndex.clear();
            }
            
            if (this.counterIndex != null)
            {
                for (final Entry<String, ICounter> entry : this.counterIndex.entrySet())
                {
                    for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                    {
                        try
                        {
                            extension.unregisterCounter(this.dispatcher, (CounterImpl) entry.getValue());
                        }
                        catch (final Exception e)
                        {
                            this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister counter", e);
                        }
                    }
                    metricRegistry.remove(entry.getKey());
                }
                this.counterIndex.clear();
            }
            
            if (this.histogramIndex != null)
            {
                for (final Entry<String, IHistogram> entry : this.histogramIndex.entrySet())
                {
                    for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                    {
                        try
                        {
                            extension.unregisterHistogram(this.dispatcher, (HistogramImpl) entry.getValue());
                        }
                        catch (final Exception e)
                        {
                            this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister histogram", e);
                        }
                    }
                    metricRegistry.remove(entry.getKey());
                }
                this.histogramIndex.clear();
            }
            
            if (this.gaugeIndex != null)
            {
                for (final Entry<String, IGauge<?>> entry : this.gaugeIndex.entrySet())
                {
                    if (entry.getValue() instanceof IExtensibleGauge<?>)
                    {
                        for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
                        {
                            try
                            {
                                extension.unregisterGauge(this.dispatcher, (IExtensibleGauge<?>) entry.getValue());
                            }
                            catch (final Exception e)
                            {
                                this.dispatcher.log(LogService.LOG_ERROR, "Exception while unregister gauge", e);
                            }
                        }
                    }
                    metricRegistry.remove(entry.getKey());
                }
                this.gaugeIndex.clear();
            }
            
            this.meterIndex = null;
            this.timerIndex = null;
            this.counterIndex = null;
            this.gaugeIndex = null;
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
    }
    
    public void registerOnExtension(final IEventDispatcherExtension extension)
    {
        try
        {
            this.metricsReadLock.lock();
            
            for (final Entry<String, IMeter> entry : this.meterIndex.entrySet())
            {
                try
                {
                    extension.registerMeter(this.dispatcher, (MeterImpl) entry.getValue());
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register meter", e);
                }
            }
            
            for (final Entry<String, ITimer> entry : this.timerIndex.entrySet())
            {
                try
                {
                    extension.registerTimer(this.dispatcher, (TimerImpl) entry.getValue());
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register timer", e);
                }
            }
            
            for (final Entry<String, ICounter> entry : this.counterIndex.entrySet())
            {
                try
                {
                    extension.registerCounter(this.dispatcher, (CounterImpl) entry.getValue());
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register counter", e);
                }
            }
            
            for (final Entry<String, IHistogram> entry : this.histogramIndex.entrySet())
            {
                try
                {
                    extension.registerHistogram(this.dispatcher, (HistogramImpl) entry.getValue());
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register histogram", e);
                }
            }
            
            for (final Entry<String, IGauge<?>> entry : this.gaugeIndex.entrySet())
            {
                if (entry.getValue() instanceof IExtensibleGauge<?>)
                {
                    try
                    {
                        extension.registerGauge(this.dispatcher, (IExtensibleGauge<?>) entry.getValue());
                    }
                    catch (final Exception e)
                    {
                        this.dispatcher.log(LogService.LOG_ERROR, "Exception while register gauge", e);
                    }
                }
            }
        }
        finally
        {
            this.metricsReadLock.unlock();
        }
    }
    
    @Override
    public IMeter meter(final String... names)
    {
        if (!this.enabled)
        {
            if (this.disabledMeter != null)
            {
                return this.disabledMeter;
            }
        }
        
        final String key = IMetrics.metricName(this.dispatcher.getId(), this.queue == null ? null : this.queue.getId(), this.taskId, POSTFIX_METER, names);
        
        try
        {
            this.metricsReadLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledMeter == null)
                {
                    this.disabledMeter = new MeterImpl(null, key, names2name(names), this);
                }
                return this.disabledMeter;
            }
            
            final IMeter meter = this.meterIndex.get(key);
            if (meter != null)
            {
                return meter;
            }
        }
        finally
        {
            this.metricsReadLock.unlock();
        }
        
        try
        {
            this.metricsWriteLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledMeter == null)
                {
                    this.disabledMeter = new MeterImpl(null, key, names2name(names), this);
                }
                return this.disabledMeter;
            }
            
            IMeter meter = this.meterIndex.get(key);
            if (meter != null)
            {
                return meter;
            }
            final MetricRegistry registry = this.dispatcher.getMetricRegistry();
            try
            {
                meter = new MeterImpl(registry.meter(key), key, names2name(names), this);
            }
            catch (final Exception e)
            {
                registry.remove(key);
                meter = new MeterImpl(registry.meter(key), key, names2name(names), this);
            }
            this.meterIndex.put(key, meter);
            
            for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
            {
                try
                {
                    extension.registerMeter(this.dispatcher, (MeterImpl) meter);
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register meter", e);
                }
            }
            
            return meter;
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
    }
    
    @Override
    public ITimer timer(final String... names)
    {
        if (!this.enabled)
        {
            if (this.disabledTimer != null)
            {
                return this.disabledTimer;
            }
        }
        
        final String key = IMetrics.metricName(this.dispatcher.getId(), this.queue == null ? null : this.queue.getId(), this.taskId, POSTFIX_TIMER, names);
        
        try
        {
            this.metricsReadLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledTimer == null)
                {
                    this.disabledTimer = new TimerImpl(null, key, names2name(names), this);
                }
                return this.disabledTimer;
            }
            
            final ITimer timer = this.timerIndex.get(key);
            if (timer != null)
            {
                return timer;
            }
        }
        finally
        {
            this.metricsReadLock.unlock();
        }
        
        try
        {
            this.metricsWriteLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledTimer == null)
                {
                    this.disabledTimer = new TimerImpl(null, key, names2name(names), this);
                }
                return this.disabledTimer;
            }
            
            ITimer timer = this.timerIndex.get(key);
            if (timer != null)
            {
                return timer;
            }
            final MetricRegistry registry = this.dispatcher.getMetricRegistry();
            try
            {
                timer = new TimerImpl(registry.timer(key), key, names2name(names), this);
            }
            catch (final Exception e)
            {
                registry.remove(key);
                timer = new TimerImpl(registry.timer(key), key, names2name(names), this);
            }
            this.timerIndex.put(key, timer);
            
            for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
            {
                try
                {
                    extension.registerTimer(this.dispatcher, (TimerImpl) timer);
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register timer", e);
                }
            }
            
            return timer;
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
    }
    
    @Override
    public ICounter counter(final String... names)
    {
        if (!this.enabled)
        {
            if (this.disabledCounter != null)
            {
                return this.disabledCounter;
            }
        }
        
        final String key = IMetrics.metricName(this.dispatcher.getId(), this.queue == null ? null : this.queue.getId(), this.taskId, POSTFIX_COUNTER, names);
        try
        {
            this.metricsReadLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledCounter == null)
                {
                    this.disabledCounter = new CounterImpl(null, key, names2name(names), this);
                }
                return this.disabledCounter;
            }
            
            final ICounter counter = this.counterIndex.get(key);
            if (counter != null)
            {
                return counter;
            }
        }
        finally
        {
            this.metricsReadLock.unlock();
        }
        
        try
        {
            this.metricsWriteLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledCounter == null)
                {
                    this.disabledCounter = new CounterImpl(null, key, names2name(names), this);
                }
                return this.disabledCounter;
            }
            
            ICounter counter = this.counterIndex.get(key);
            if (counter != null)
            {
                return counter;
            }
            final MetricRegistry registry = this.dispatcher.getMetricRegistry();
            try
            {
                counter = new CounterImpl(registry.counter(key), key, names2name(names), this);
            }
            catch (final Exception e)
            {
                registry.remove(key);
                counter = new CounterImpl(registry.counter(key), key, names2name(names), this);
            }
            this.counterIndex.put(key, counter);
            
            for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
            {
                try
                {
                    extension.registerCounter(this.dispatcher, (CounterImpl) counter);
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register counter", e);
                }
            }
            
            return counter;
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
    }
    
    @Override
    public IHistogram histogram(final String... names)
    {
        if (!this.enabled)
        {
            if (this.disabledHistogram != null)
            {
                return this.disabledHistogram;
            }
        }
        
        final String key = IMetrics.metricName(this.dispatcher.getId(), this.queue == null ? null : this.queue.getId(), this.taskId, POSTFIX_HISTORGRAM, names);
        try
        {
            this.metricsReadLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledHistogram == null)
                {
                    this.disabledHistogram = new HistogramImpl(null, key, names2name(names), this);
                }
                return this.disabledHistogram;
            }
            
            final IHistogram histogram = this.histogramIndex.get(key);
            if (histogram != null)
            {
                return histogram;
            }
        }
        finally
        {
            this.metricsReadLock.unlock();
        }
        
        try
        {
            this.metricsWriteLock.lock();
            
            if (!this.enabled)
            {
                if (this.disabledHistogram == null)
                {
                    this.disabledHistogram = new HistogramImpl(null, key, names2name(names), this);
                }
                return this.disabledHistogram;
            }
            
            IHistogram histogram = this.histogramIndex.get(key);
            if (histogram != null)
            {
                return histogram;
            }
            final MetricRegistry registry = this.dispatcher.getMetricRegistry();
            try
            {
                histogram = new HistogramImpl(registry.histogram(key), key, names2name(names), this);
            }
            catch (final Exception e)
            {
                registry.remove(key);
                histogram = new HistogramImpl(registry.histogram(key), key, names2name(names), this);
            }
            this.histogramIndex.put(key, histogram);
            
            for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
            {
                try
                {
                    extension.registerHistogram(this.dispatcher, (HistogramImpl) histogram);
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "Exception while register histogram", e);
                }
            }
            
            return histogram;
        }
        finally
        {
            this.metricsWriteLock.unlock();
        }
    }
    
    public void updateCounter(final CounterImpl counter)
    {
        for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
        {
            try
            {
                extension.updateCounter(this.dispatcher, counter);
            }
            catch (final Exception e)
            {
                this.dispatcher.log(LogService.LOG_ERROR, "Exception while update counter", e);
            }
        }
    }
    
    public void updateMeter(final MeterImpl meter)
    {
        for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
        {
            try
            {
                extension.updateMeter(this.dispatcher, meter);
            }
            catch (final Exception e)
            {
                this.dispatcher.log(LogService.LOG_ERROR, "Exception while update meter", e);
            }
        }
    }
    
    public void updateHistogram(final HistogramImpl histogram)
    {
        for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
        {
            try
            {
                extension.updateHistogram(this.dispatcher, histogram);
            }
            catch (final Exception e)
            {
                this.dispatcher.log(LogService.LOG_ERROR, "Exception while update histogram", e);
            }
        }
    }
    
    public void updateTimer(final TimerImpl timer)
    {
        for (final IEventDispatcherExtension extension : this.dispatcher.getEventDispatcherExtensionList())
        {
            try
            {
                extension.updateTimer(this.dispatcher, timer);
            }
            catch (final Exception e)
            {
                this.dispatcher.log(LogService.LOG_ERROR, "Exception while update timer", e);
            }
        }
    }
    
    private String names2name(final String... names)
    {
        final StringBuilder builder = new StringBuilder();
        boolean first = true;
        
        for (final String name : names)
        {
            if (!first)
            {
                builder.append(".");
            }
            first = false;
            builder.append(name);
        }
        
        return builder.toString();
    }
    
}

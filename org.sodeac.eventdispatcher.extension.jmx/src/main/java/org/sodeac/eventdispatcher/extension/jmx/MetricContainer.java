/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.extension.jmx;

import java.lang.management.ManagementFactory;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock;

import javax.management.InstanceAlreadyExistsException;
import javax.management.InstanceNotFoundException;
import javax.management.ObjectName;

import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.extension.api.IExtensibleCounter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleGauge;
import org.sodeac.eventdispatcher.extension.api.IExtensibleHistogram;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMeter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleTimer;

public class MetricContainer
{
    private final String objectNamePrefix;
    private EventDispatcherJavaManagementExtension extension = null;
    private Map<IExtensibleCounter, Counter> counterIndex = null;
    private Map<IExtensibleMeter, Meter> meterIndex = null;
    private Map<IExtensibleHistogram, Histogram> histogramIndex = null;
    private Map<IExtensibleTimer, Timer> timerIndex = null;
    private Map<IExtensibleGauge<?>, Gauge> gaugeIndex = null;
    
    private ReentrantReadWriteLock lock = null;
    private ReadLock readLock = null;
    private WriteLock writeLock = null;
    
    public MetricContainer(final String objectNamePrefix, final EventDispatcherJavaManagementExtension extension)
    {
        super();
        this.objectNamePrefix = objectNamePrefix;
        this.extension = extension;
        
        this.lock = new ReentrantReadWriteLock(true);
        this.readLock = this.lock.readLock();
        this.writeLock = this.lock.writeLock();
        
        this.counterIndex = new HashMap<IExtensibleCounter, Counter>();
        this.meterIndex = new HashMap<IExtensibleMeter, Meter>();
        this.histogramIndex = new HashMap<IExtensibleHistogram, Histogram>();
        this.timerIndex = new HashMap<IExtensibleTimer, Timer>();
        this.gaugeIndex = new HashMap<IExtensibleGauge<?>, Gauge>();
    }
    
    public void dispose()
    {
        this.writeLock.lock();
        try
        {
            for (final Entry<IExtensibleCounter, Counter> entry : this.counterIndex.entrySet())
            {
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().counterObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                catch (final Exception e)
                {
                    this.extension.log(LogService.LOG_ERROR, "clean counter", e);
                }
            }
            this.counterIndex.clear();
            
            for (final Entry<IExtensibleMeter, Meter> entry : this.meterIndex.entrySet())
            {
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().meterObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                catch (final Exception e)
                {
                    this.extension.log(LogService.LOG_ERROR, "clean meter", e);
                }
            }
            this.meterIndex.clear();
            
            for (final Entry<IExtensibleHistogram, Histogram> entry : this.histogramIndex.entrySet())
            {
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().histogramObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                catch (final Exception e)
                {
                    this.extension.log(LogService.LOG_ERROR, "clean histogram", e);
                }
            }
            this.histogramIndex.clear();
            
            for (final Entry<IExtensibleTimer, Timer> entry : this.timerIndex.entrySet())
            {
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().timerObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                catch (final Exception e)
                {
                    this.extension.log(LogService.LOG_ERROR, "clean timer", e);
                }
            }
            this.timerIndex.clear();
            
            for (final Entry<IExtensibleGauge<?>, Gauge> entry : this.gaugeIndex.entrySet())
            {
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().gaugeObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                catch (final Exception e)
                {
                    this.extension.log(LogService.LOG_ERROR, "clean gauge", e);
                }
            }
            this.gaugeIndex.clear();
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    public void registerCounter(final IExtensibleCounter counter)
    {
        Counter counterBean = null;
        this.readLock.lock();
        try
        {
            counterBean = this.counterIndex.get(counter);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (counterBean == null)
        {
            this.writeLock.lock();
            try
            {
                counterBean = this.counterIndex.get(counter);
                if (counterBean == null)
                {
                    ObjectName objectName = null;
                    try
                    {
                        objectName = new ObjectName(this.objectNamePrefix + ",metric=counter,name=" + counter.getName());
                        counterBean = new Counter(objectName, counter);
                        this.counterIndex.put(counter, counterBean);
                        ManagementFactory.getPlatformMBeanServer().registerMBean(counterBean, objectName);
                    }
                    catch (final InstanceAlreadyExistsException e)
                    {
                        try
                        {
                            ManagementFactory.getPlatformMBeanServer().unregisterMBean(objectName);
                        }
                        catch (final Exception ie)
                        {
                        }
                        try
                        {
                            counterBean = new Counter(objectName, counter);
                            this.counterIndex.put(counter, counterBean);
                            ManagementFactory.getPlatformMBeanServer().registerMBean(counterBean, objectName);
                        }
                        catch (final Exception ie)
                        {
                            this.extension.log(LogService.LOG_ERROR, "re-register counter", e);
                        }
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "register counter", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void unregisterCounter(final IExtensibleCounter counter)
    {
        Counter counterBean = null;
        this.readLock.lock();
        try
        {
            counterBean = this.counterIndex.get(counter);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (counterBean == null)
        {
            this.writeLock.lock();
            try
            {
                counterBean = this.counterIndex.remove(counter);
                if (counterBean != null)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(counterBean.counterObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "unregister counter", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void registerMeter(final IExtensibleMeter meter)
    {
        Meter meterBean = null;
        this.readLock.lock();
        try
        {
            meterBean = this.meterIndex.get(meter);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (meterBean == null)
        {
            this.writeLock.lock();
            try
            {
                meterBean = this.meterIndex.get(meter);
                if (meterBean == null)
                {
                    ObjectName objectName = null;
                    try
                    {
                        objectName = new ObjectName(this.objectNamePrefix + ",metric=meter,name=" + meter.getName());
                        meterBean = new Meter(objectName, meter);
                        this.meterIndex.put(meter, meterBean);
                        ManagementFactory.getPlatformMBeanServer().registerMBean(meterBean, objectName);
                    }
                    catch (final InstanceAlreadyExistsException e)
                    {
                        try
                        {
                            ManagementFactory.getPlatformMBeanServer().unregisterMBean(objectName);
                        }
                        catch (final Exception ie)
                        {
                        }
                        try
                        {
                            meterBean = new Meter(objectName, meter);
                            this.meterIndex.put(meter, meterBean);
                            ManagementFactory.getPlatformMBeanServer().registerMBean(meterBean, objectName);
                        }
                        catch (final Exception ie)
                        {
                            this.extension.log(LogService.LOG_ERROR, "re-register meter", e);
                        }
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "register meter", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void unregisterMeter(final IExtensibleMeter meter)
    {
        Meter meterBean = null;
        this.readLock.lock();
        try
        {
            meterBean = this.meterIndex.get(meter);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (meterBean == null)
        {
            this.writeLock.lock();
            try
            {
                meterBean = this.meterIndex.remove(meter);
                if (meterBean != null)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(meterBean.meterObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "unregister meter", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void registerHistogram(final IExtensibleHistogram histogram)
    {
        Histogram histogramBean = null;
        this.readLock.lock();
        try
        {
            histogramBean = this.histogramIndex.get(histogram);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (histogramBean == null)
        {
            this.writeLock.lock();
            try
            {
                histogramBean = this.histogramIndex.get(histogram);
                if (histogramBean == null)
                {
                    ObjectName objectName = null;
                    try
                    {
                        objectName = new ObjectName(this.objectNamePrefix + ",metric=histogram,name=" + histogram.getName());
                        histogramBean = new Histogram(objectName, histogram);
                        this.histogramIndex.put(histogram, histogramBean);
                        ManagementFactory.getPlatformMBeanServer().registerMBean(histogramBean, objectName);
                    }
                    catch (final InstanceAlreadyExistsException e)
                    {
                        try
                        {
                            ManagementFactory.getPlatformMBeanServer().unregisterMBean(objectName);
                        }
                        catch (final Exception ie)
                        {
                        }
                        try
                        {
                            histogramBean = new Histogram(objectName, histogram);
                            this.histogramIndex.put(histogram, histogramBean);
                            ManagementFactory.getPlatformMBeanServer().registerMBean(histogramBean, objectName);
                        }
                        catch (final Exception ie)
                        {
                            this.extension.log(LogService.LOG_ERROR, "re-register histogram", e);
                        }
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "register histogram", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void unregisterHistogram(final IExtensibleHistogram histogram)
    {
        Histogram histogramBean = null;
        this.readLock.lock();
        try
        {
            histogramBean = this.histogramIndex.get(histogram);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (histogramBean == null)
        {
            this.writeLock.lock();
            try
            {
                histogramBean = this.histogramIndex.remove(histogram);
                if (histogramBean != null)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(histogramBean.histogramObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "unregister histogram", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void registerTimer(final IExtensibleTimer timer)
    {
        Timer timerBean = null;
        this.readLock.lock();
        try
        {
            timerBean = this.timerIndex.get(timer);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (timerBean == null)
        {
            this.writeLock.lock();
            try
            {
                timerBean = this.timerIndex.get(timer);
                if (timerBean == null)
                {
                    ObjectName objectName = null;
                    try
                    {
                        objectName = new ObjectName(this.objectNamePrefix + ",metric=timer,name=" + timer.getName());
                        timerBean = new Timer(objectName, timer);
                        this.timerIndex.put(timer, timerBean);
                        ManagementFactory.getPlatformMBeanServer().registerMBean(timerBean, objectName);
                    }
                    catch (final InstanceAlreadyExistsException e)
                    {
                        try
                        {
                            ManagementFactory.getPlatformMBeanServer().unregisterMBean(objectName);
                        }
                        catch (final Exception ie)
                        {
                        }
                        try
                        {
                            timerBean = new Timer(objectName, timer);
                            this.timerIndex.put(timer, timerBean);
                            ManagementFactory.getPlatformMBeanServer().registerMBean(timerBean, objectName);
                        }
                        catch (final Exception ie)
                        {
                            this.extension.log(LogService.LOG_ERROR, "re-register timer", e);
                        }
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "register timer", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void unregisterTimer(final IExtensibleTimer timer)
    {
        Timer timerBean = null;
        this.readLock.lock();
        try
        {
            timerBean = this.timerIndex.get(timer);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (timerBean == null)
        {
            this.writeLock.lock();
            try
            {
                timerBean = this.timerIndex.remove(timer);
                if (timerBean != null)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(timerBean.timerObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "unregister timer", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void registerGauge(final IExtensibleGauge<?> gauge)
    {
        Gauge gaugeBean = null;
        this.readLock.lock();
        try
        {
            gaugeBean = this.gaugeIndex.get(gauge);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (gaugeBean == null)
        {
            this.writeLock.lock();
            try
            {
                gaugeBean = this.gaugeIndex.get(gauge);
                if (gaugeBean == null)
                {
                    ObjectName objectName = null;
                    try
                    {
                        objectName = new ObjectName(this.objectNamePrefix + ",metric=gauge,name=" + gauge.getName());
                        gaugeBean = new Gauge(objectName, gauge);
                        this.gaugeIndex.put(gauge, gaugeBean);
                        ManagementFactory.getPlatformMBeanServer().registerMBean(gaugeBean, objectName);
                    }
                    catch (final InstanceAlreadyExistsException e)
                    {
                        try
                        {
                            ManagementFactory.getPlatformMBeanServer().unregisterMBean(objectName);
                        }
                        catch (final Exception ie)
                        {
                        }
                        try
                        {
                            gaugeBean = new Gauge(objectName, gauge);
                            this.gaugeIndex.put(gauge, gaugeBean);
                            ManagementFactory.getPlatformMBeanServer().registerMBean(gaugeBean, objectName);
                        }
                        catch (final Exception ie)
                        {
                            this.extension.log(LogService.LOG_ERROR, "re-register gauge", e);
                        }
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "register gauge", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
    
    public void unregisterGauge(final IExtensibleGauge<?> gauge)
    {
        Gauge gaugeBean = null;
        this.readLock.lock();
        try
        {
            gaugeBean = this.gaugeIndex.get(gauge);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (gaugeBean == null)
        {
            this.writeLock.lock();
            try
            {
                gaugeBean = this.gaugeIndex.remove(gauge);
                if (gaugeBean != null)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(gaugeBean.gaugeObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        this.extension.log(LogService.LOG_ERROR, "unregister gauge", e);
                    }
                }
            }
            finally
            {
                this.writeLock.unlock();
            }
        }
    }
}

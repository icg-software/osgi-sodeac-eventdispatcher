/*******************************************************************************
 * Copyright (c) 2018, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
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
import javax.management.MBeanServer;
import javax.management.MalformedObjectNameException;
import javax.management.ObjectName;

import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.EventDispatcherConstants;
import org.sodeac.eventdispatcher.api.IQueueController;
import org.sodeac.eventdispatcher.extension.api.IExtensibleCounter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleEventDispatcher;
import org.sodeac.eventdispatcher.extension.api.IExtensibleGauge;
import org.sodeac.eventdispatcher.extension.api.IExtensibleHistogram;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMeter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMetrics;
import org.sodeac.eventdispatcher.extension.api.IExtensibleQueue;
import org.sodeac.eventdispatcher.extension.api.IExtensibleTimer;

public class EventDispatcher implements EventDispatcherMBean
{
    protected EventDispatcherJavaManagementExtension eventDispatcherExtension;
    protected IExtensibleEventDispatcher eventDispatcher;
    protected ObjectName managemantObjectName;
    protected String bundleId;
    protected String bundleVersion;
    protected String id = "";
    
    private Map<IQueueController, EventController> eventControllerIndex = null;
    private Map<String, String> eventControllerObjectNameIndex = null;
    private Map<IExtensibleQueue, EventQueue> eventQueueIndex = null;
    private Map<String, String> eventQueueObjectNameIndex = null;
    
    private MetricContainer metricContainer = null;
    
    private ReentrantReadWriteLock lock = null;
    private ReadLock readLock = null;
    private WriteLock writeLock = null;
    
    public EventDispatcher(final EventDispatcherJavaManagementExtension eventDispatcherExtension, final IExtensibleEventDispatcher eventDispatcher) throws MalformedObjectNameException
    {
        super();
        this.eventDispatcher = eventDispatcher;
        this.id = eventDispatcher.getId();
        this.bundleId = eventDispatcher.getBundleId();
        this.bundleVersion = eventDispatcher.getBundleVersion();
        this.eventDispatcherExtension = eventDispatcherExtension;
        
        this.eventControllerIndex = new HashMap<IQueueController, EventController>();
        this.eventControllerObjectNameIndex = new HashMap<String, String>();
        this.eventQueueIndex = new HashMap<IExtensibleQueue, EventQueue>();
        this.eventQueueObjectNameIndex = new HashMap<String, String>();
        this.lock = new ReentrantReadWriteLock(true);
        this.readLock = this.lock.readLock();
        this.writeLock = this.lock.writeLock();
        
        final String objectNamePrefix = getObjectNamePrefix();
        this.metricContainer = new MetricContainer(objectNamePrefix + ",dispatchermetrics=metrics", eventDispatcherExtension);
        this.managemantObjectName = new ObjectName(objectNamePrefix + ",name=about");
    }
    
    public String getObjectNamePrefix()
    {
        return "org.sodeac:sodeacproject=eventdispatcher,dispatcherinstance=" + this.eventDispatcher.getId();
    }
    
    @Override
    public String getId()
    {
        return this.id;
    }
    
    public void setId(final String id)
    {
        this.id = id;
    }
    
    @Override
    public String getBundleId()
    {
        return this.bundleId;
    }
    
    public void setBundleId(final String bundleId)
    {
        this.bundleId = bundleId;
    }
    
    @Override
    public String getBundleVersion()
    {
        return this.bundleVersion;
    }
    
    public void setBundleVersion(final String bundleVersion)
    {
        this.bundleVersion = bundleVersion;
    }
    
    @Override
    public String printInfo()
    {
        return this.eventDispatcher.toString();
    }
    
    public void setConnected(final boolean connected)
    {
        this.writeLock.lock();
        try
        {
            if (!connected)
            {
                for (final Entry<IExtensibleQueue, EventQueue> entry : this.eventQueueIndex.entrySet())
                {
                    try
                    {
                        entry.getValue().dispose();
                    }
                    catch (final Exception e)
                    {
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "dispose event queue", e);
                    }
                    
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().queueObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister event qeueue", e);
                    }
                }
                this.eventQueueIndex.clear();
                
                for (final Entry<IQueueController, EventController> entry : this.eventControllerIndex.entrySet())
                {
                    try
                    {
                        entry.getValue().dispose();
                    }
                    catch (final Exception e)
                    {
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "dispose controller", e);
                    }
                    
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(entry.getValue().controllerObjectName);
                    }
                    catch (final InstanceNotFoundException e)
                    {
                    }
                    catch (final Exception e)
                    {
                        e.printStackTrace();
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister event controller", e);
                    }
                }
                this.eventControllerIndex.clear();
                
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(this.managemantObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                catch (final Exception e)
                {
                    this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister event eventdispatcher", e);
                }
                
                this.metricContainer.dispose();
            }
            else
            {
                try
                {
                    ManagementFactory.getPlatformMBeanServer().registerMBean(this, this.managemantObjectName);
                }
                catch (final Exception e)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(this.managemantObjectName);
                        ManagementFactory.getPlatformMBeanServer().registerMBean(this, this.managemantObjectName);
                    }
                    catch (final Exception e2)
                    {
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister event eventdispatcher", e2);
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register event eventdispatcher", e);
                    }
                    
                }
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    public void registerEventController(final IQueueController eventController, final Map<String, ?> properties)
    {
        this.writeLock.lock();
        try
        {
            try
            {
                final MBeanServer mBeanServer = ManagementFactory.getPlatformMBeanServer();
                
                String name = eventController.getClass().getSimpleName();
                if ((properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME) != null) && (!properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME).toString().isEmpty()))
                {
                    name = properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME).toString();
                }
                
                String category = null;
                if ((properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY) != null) && (!properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY).toString().isEmpty()))
                {
                    category = properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY).toString();
                }
                
                int counter = 2;
                String objectNamePrefix = null;
                ObjectName controllerObjectName = null;
                if ((category == null) || category.isEmpty())
                {
                    category = "default";
                }
                
                objectNamePrefix = getObjectNamePrefix() + ",objecttype=controller" + ",category=" + category + ",name=" + name;
                String inUse = this.eventControllerObjectNameIndex.get(objectNamePrefix);
                counter = 2;
                while (inUse != null)
                {
                    objectNamePrefix = getObjectNamePrefix() + ",objecttype=controller" + ",category=" + category + ",name=" + name + counter;
                    inUse = this.eventControllerObjectNameIndex.get(objectNamePrefix);
                    counter++;
                }
                this.eventControllerObjectNameIndex.put(objectNamePrefix, objectNamePrefix);
                
                controllerObjectName = new ObjectName(objectNamePrefix);
                final EventController eventControllerBean = new EventController(eventController, properties, controllerObjectName, objectNamePrefix);
                this.eventControllerIndex.put(eventController, eventControllerBean);
                try
                {
                    mBeanServer.registerMBean(eventControllerBean, controllerObjectName);
                }
                catch (final InstanceAlreadyExistsException e)
                {
                    try
                    {
                        ManagementFactory.getPlatformMBeanServer().unregisterMBean(controllerObjectName);
                    }
                    catch (final Exception ie)
                    {
                    }
                    try
                    {
                        mBeanServer.registerMBean(eventControllerBean, controllerObjectName);
                    }
                    catch (final Exception ie)
                    {
                        this.eventDispatcherExtension.log(LogService.LOG_ERROR, "re-register eventcontroller", e);
                    }
                }
                catch (final Exception e)
                {
                    this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register eventcontroller", e);
                }
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register eventcontroller", e);
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    public void registerEventQueue(final IExtensibleQueue extensibleQueue)
    {
        this.writeLock.lock();
        try
        {
            try
            {
                final MBeanServer mBeanServer = ManagementFactory.getPlatformMBeanServer();
                
                final String name = extensibleQueue.getId();
                String category = extensibleQueue.getCategory();
                
                int counter = 2;
                String objectNamePrefix = null;
                
                if (category == null)
                {
                    category = "default";
                }
                
                objectNamePrefix = getObjectNamePrefix() + ",objecttype=queue,category=" + category + ",queueid=" + name;
                String inUse = this.eventQueueObjectNameIndex.get(objectNamePrefix);
                counter = 2;
                while (inUse != null)
                {
                    objectNamePrefix = getObjectNamePrefix() + ",objecttype=queue,category=" + category + ",queueid=" + name + counter;
                    inUse = this.eventQueueObjectNameIndex.get(objectNamePrefix);
                    counter++;
                }
                this.eventQueueObjectNameIndex.put(objectNamePrefix, objectNamePrefix);
                
                final ObjectName queueObjectName = new ObjectName(objectNamePrefix + ",name=about");
                final EventQueue eventQueueBean = new EventQueue(this.eventDispatcherExtension, extensibleQueue, queueObjectName, objectNamePrefix);
                this.eventQueueIndex.put(extensibleQueue, eventQueueBean);
                mBeanServer.registerMBean(eventQueueBean, queueObjectName);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register eventqueue", e);
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    public void unregisterEventController(final IQueueController eventController)
    {
        this.writeLock.lock();
        try
        {
            try
            {
                final EventController eventControllerBean = this.eventControllerIndex.get(eventController);
                if (eventControllerBean == null)
                {
                    return;
                }
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(eventControllerBean.controllerObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                this.eventControllerIndex.remove(eventController);
                this.eventControllerObjectNameIndex.remove(eventControllerBean.objectNamePrefix);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister eventcontroller", e);
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    public void unregisterEventQueue(final IExtensibleQueue eventQueue)
    {
        this.writeLock.lock();
        try
        {
            try
            {
                final EventQueue eventQueueBean = this.eventQueueIndex.get(eventQueue);
                if (eventQueueBean == null)
                {
                    return;
                }
                try
                {
                    ManagementFactory.getPlatformMBeanServer().unregisterMBean(eventQueueBean.queueObjectName);
                }
                catch (final InstanceNotFoundException e)
                {
                }
                this.eventQueueIndex.remove(eventQueue);
                this.eventQueueObjectNameIndex.remove(eventQueueBean.objectNamePrefix);
                eventQueueBean.dispose();
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister eventqueue", e);
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    public void registerEventDispatcher()
    {
        try
        {
            ManagementFactory.getPlatformMBeanServer().registerMBean(this, this.managemantObjectName);
        }
        catch (final Exception e)
        {
            try
            {
                ManagementFactory.getPlatformMBeanServer().unregisterMBean(this.managemantObjectName);
                ManagementFactory.getPlatformMBeanServer().registerMBean(this, this.managemantObjectName);
            }
            catch (final Exception e2)
            {
                e.printStackTrace();
                e2.printStackTrace();
            }
            
        }
    }
    
    public void registerCounter(final IExtensibleCounter counter)
    {
        final IExtensibleMetrics metrics = counter.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.registerCounter(counter);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register counter", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.registerCounter(counter);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register counter", e);
        }
    }
    
    public void unregisterCounter(final IExtensibleCounter counter)
    {
        final IExtensibleMetrics metrics = counter.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.unregisterCounter(counter);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister counter", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.unregisterCounter(counter);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister counter", e);
        }
    }
    
    public void registerMeter(final IExtensibleMeter meter)
    {
        final IExtensibleMetrics metrics = meter.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.registerMeter(meter);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register meter", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.registerMeter(meter);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register meter", e);
        }
    }
    
    public void unregisterMeter(final IExtensibleMeter meter)
    {
        final IExtensibleMetrics metrics = meter.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.unregisterMeter(meter);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister meter", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.unregisterMeter(meter);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister meter", e);
        }
    }
    
    public void registerHistogram(final IExtensibleHistogram histogram)
    {
        final IExtensibleMetrics metrics = histogram.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.registerHistogram(histogram);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register histogram", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.registerHistogram(histogram);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register histogram", e);
        }
    }
    
    public void unregisterHistogram(final IExtensibleHistogram histogram)
    {
        final IExtensibleMetrics metrics = histogram.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.unregisterHistogram(histogram);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister histogram", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.unregisterHistogram(histogram);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister histogram", e);
        }
    }
    
    public void registerTimer(final IExtensibleTimer timer)
    {
        final IExtensibleMetrics metrics = timer.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.registerTimer(timer);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register timer", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.registerTimer(timer);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register timer", e);
        }
    }
    
    public void unregisterTimer(final IExtensibleTimer timer)
    {
        final IExtensibleMetrics metrics = timer.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.unregisterTimer(timer);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister timer", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.unregisterTimer(timer);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister timer", e);
        }
    }
    
    public void registerGauge(final IExtensibleGauge<?> gauge)
    {
        final IExtensibleMetrics metrics = gauge.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.registerGauge(gauge);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register gauge", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.registerGauge(gauge);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "register gauge", e);
        }
    }
    
    public void unregisterGauge(final IExtensibleGauge<?> gauge)
    {
        final IExtensibleMetrics metrics = gauge.getMetrics();
        final IExtensibleQueue extensibleQueue = metrics.getQueue();
        if (metrics.getTaskId() != null)
        {
            return;
        }
        
        if (extensibleQueue == null)
        {
            try
            {
                this.metricContainer.unregisterGauge(gauge);
            }
            catch (final Exception e)
            {
                this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister gauge", e);
            }
            return;
        }
        
        EventQueue eventQueueBean = null;
        this.readLock.lock();
        try
        {
            eventQueueBean = this.eventQueueIndex.get(extensibleQueue);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (eventQueueBean == null)
        {
            return;
        }
        
        try
        {
            eventQueueBean.unregisterGauge(gauge);
        }
        catch (final Exception e)
        {
            this.eventDispatcherExtension.log(LogService.LOG_ERROR, "unregister gauge", e);
        }
    }
}

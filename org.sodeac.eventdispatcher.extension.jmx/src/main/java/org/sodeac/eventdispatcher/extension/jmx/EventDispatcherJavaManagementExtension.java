/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.extension.jmx;

import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.IQueueController;
import org.sodeac.eventdispatcher.extension.api.IEventDispatcherExtension;
import org.sodeac.eventdispatcher.extension.api.IExtensibleCounter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleEventDispatcher;
import org.sodeac.eventdispatcher.extension.api.IExtensibleGauge;
import org.sodeac.eventdispatcher.extension.api.IExtensibleHistogram;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMeter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleQueue;
import org.sodeac.eventdispatcher.extension.api.IExtensibleTimer;

@Component(service = IEventDispatcherExtension.class)
public class EventDispatcherJavaManagementExtension implements IEventDispatcherExtension
{
    public EventDispatcherJavaManagementExtension()
    {
        super();
        
        this.eventDispatcherIndex = new HashMap<IExtensibleEventDispatcher, EventDispatcher>();
        this.lock = new ReentrantReadWriteLock(true);
        this.readLock = this.lock.readLock();
        this.writeLock = this.lock.writeLock();
    }
    
    private volatile ComponentContext context = null;
    
    @Reference(cardinality = ReferenceCardinality.OPTIONAL, policy = ReferencePolicy.DYNAMIC)
    protected volatile LogService logService = null;
    
    private Map<IExtensibleEventDispatcher, EventDispatcher> eventDispatcherIndex = null;
    
    private ReentrantReadWriteLock lock = null;
    private ReadLock readLock = null;
    private WriteLock writeLock = null;
    
    @Activate
    private void activate(final ComponentContext context, final Map<String, ?> properties)
    {
        this.context = context;
    }
    
    @Deactivate
    private void deactivate(final ComponentContext context)
    {
        for (final Entry<IExtensibleEventDispatcher, EventDispatcher> entry : this.eventDispatcherIndex.entrySet())
        {
            unregisterEventDispatcher(entry.getKey());
        }
        this.context = null;
    }
    
    @Override
    public void registerEventDispatcher(final IExtensibleEventDispatcher dispatcher)
    {
        this.writeLock.lock();
        try
        {
            try
            {
                final EventDispatcher found = this.eventDispatcherIndex.get(dispatcher);
                if (found != null)
                {
                    found.setConnected(false);
                    this.eventDispatcherIndex.remove(dispatcher);
                }
                
                final EventDispatcher eventDispatcherBean = new EventDispatcher(this, dispatcher);
                this.eventDispatcherIndex.put(dispatcher, eventDispatcherBean);
                eventDispatcherBean.setConnected(true);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "register event dispatcher", e);
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    @Override
    public void unregisterEventDispatcher(final IExtensibleEventDispatcher dispatcher)
    {
        this.writeLock.lock();
        try
        {
            try
            {
                final EventDispatcher found = this.eventDispatcherIndex.get(dispatcher);
                if (found != null)
                {
                    found.setConnected(false);
                    this.eventDispatcherIndex.remove(dispatcher);
                }
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "unregister event dispatcher", e);
            }
        }
        finally
        {
            this.writeLock.unlock();
        }
    }
    
    @Override
    public void registerEventController(final IExtensibleEventDispatcher dispatcher, final IQueueController eventController, final Map<String, ?> properties)
    {
        this.readLock.lock();
        try
        {
            try
            {
                final EventDispatcher found = this.eventDispatcherIndex.get(dispatcher);
                if (found == null)
                {
                    return;
                }
                
                found.registerEventController(eventController, properties);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "register event controller", e);
            }
        }
        finally
        {
            this.readLock.unlock();
        }
    }
    
    @Override
    public void unregisterEventController(final IExtensibleEventDispatcher dispatcher, final IQueueController eventController)
    {
        this.readLock.lock();
        try
        {
            try
            {
                final EventDispatcher found = this.eventDispatcherIndex.get(dispatcher);
                if (found == null)
                {
                    return;
                }
                
                found.unregisterEventController(eventController);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "register event controller", e);
            }
            
        }
        finally
        {
            this.readLock.unlock();
        }
        
    }
    
    protected void log(final int logServiceLevel, final String logMessage, final Throwable e)
    {
        
        try
        {
            final LogService logService = this.logService;
            final ComponentContext context = this.context;
            
            if (logService != null)
            {
                logService.log(context == null ? null : context.getServiceReference(), logServiceLevel, logMessage, e);
            }
            else
            {
                if (logServiceLevel == LogService.LOG_ERROR)
                {
                    System.err.println(logMessage);
                }
                if (e != null)
                {
                    e.printStackTrace();
                }
            }
        }
        catch (final Exception ie)
        {
            ie.printStackTrace();
        }
    }
    
    @Override
    public void registerEventQueue(final IExtensibleEventDispatcher dispatcher, final IExtensibleQueue extensibleQueue)
    {
        this.readLock.lock();
        try
        {
            try
            {
                final EventDispatcher found = this.eventDispatcherIndex.get(dispatcher);
                if (found == null)
                {
                    return;
                }
                
                found.registerEventQueue(extensibleQueue);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "register event queue", e);
            }
        }
        finally
        {
            this.readLock.unlock();
        }
    }
    
    @Override
    public void unregisterEventQueue(final IExtensibleEventDispatcher dispatcher, final IExtensibleQueue extensibleQueue)
    {
        this.readLock.lock();
        try
        {
            try
            {
                final EventDispatcher found = this.eventDispatcherIndex.get(dispatcher);
                if (found == null)
                {
                    return;
                }
                
                found.unregisterEventQueue(extensibleQueue);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "register event queue", e);
            }
            
        }
        finally
        {
            this.readLock.unlock();
        }
    }
    
    @Override
    public void registerCounter(final IExtensibleEventDispatcher dispatcher, final IExtensibleCounter counter)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.registerCounter(counter);
    }
    
    @Override
    public void updateCounter(final IExtensibleEventDispatcher dispatcher, final IExtensibleCounter counter)
    { }
    
    @Override
    public void unregisterCounter(final IExtensibleEventDispatcher dispatcher, final IExtensibleCounter counter)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.unregisterCounter(counter);
    }
    
    @Override
    public void registerMeter(final IExtensibleEventDispatcher dispatcher, final IExtensibleMeter meter)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.registerMeter(meter);
    }
    
    @Override
    public void updateMeter(final IExtensibleEventDispatcher dispatcher, final IExtensibleMeter meter)
    { }
    
    @Override
    public void unregisterMeter(final IExtensibleEventDispatcher dispatcher, final IExtensibleMeter meter)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.unregisterMeter(meter);
    }
    
    @Override
    public void registerHistogram(final IExtensibleEventDispatcher dispatcher, final IExtensibleHistogram histogram)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.registerHistogram(histogram);
    }
    
    @Override
    public void updateHistogram(final IExtensibleEventDispatcher dispatcher, final IExtensibleHistogram histogram)
    { }
    
    @Override
    public void unregisterHistogram(final IExtensibleEventDispatcher dispatcher, final IExtensibleHistogram histogram)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.unregisterHistogram(histogram);
    }
    
    @Override
    public void registerTimer(final IExtensibleEventDispatcher dispatcher, final IExtensibleTimer timer)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.registerTimer(timer);
    }
    
    @Override
    public void updateTimer(final IExtensibleEventDispatcher dispatcher, final IExtensibleTimer timer)
    { }
    
    @Override
    public void unregisterTimer(final IExtensibleEventDispatcher dispatcher, final IExtensibleTimer timer)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.unregisterTimer(timer);
    }
    
    @Override
    public void registerGauge(final IExtensibleEventDispatcher dispatcher, final IExtensibleGauge<?> gauge)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.registerGauge(gauge);
    }
    
    @Override
    public void unregisterGauge(final IExtensibleEventDispatcher dispatcher, final IExtensibleGauge<?> gauge)
    {
        EventDispatcher found = null;
        this.readLock.lock();
        try
        {
            found = this.eventDispatcherIndex.get(dispatcher);
        }
        finally
        {
            this.readLock.unlock();
        }
        
        if (found == null)
        {
            return;
        }
        
        found.unregisterGauge(gauge);
    }
    
}

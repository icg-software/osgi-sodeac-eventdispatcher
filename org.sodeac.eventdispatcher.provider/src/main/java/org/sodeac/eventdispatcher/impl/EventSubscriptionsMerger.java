/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.osgi.framework.ServiceRegistration;
import org.osgi.service.event.EventConstants;
import org.osgi.service.event.EventHandler;
import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.EventType;
import org.sodeac.eventdispatcher.api.QueueComponentConfiguration;

public class EventSubscriptionsMerger
{
    private final QueueImpl queue;
    private final Map<String, QueueComponentConfiguration.SubscribeEvent> subscriptionIndex;
    private final Map<String, ConsumeEventHandler> eventHandlerIndex;
    
    protected EventSubscriptionsMerger(final QueueImpl queue, final ControllerContainer remove, final ControllerContainer add)
    {
        super();
        this.queue = queue;
        this.subscriptionIndex = new HashMap<String, QueueComponentConfiguration.SubscribeEvent>();
        this.eventHandlerIndex = new HashMap<String, ConsumeEventHandler>();
        this.analyse(remove, add);
    }
    
    private void analyse(final ControllerContainer remove, final ControllerContainer add)
    {
        this.subscriptionIndex.clear();
        this.eventHandlerIndex.clear();
        String key;
        
        for (final ControllerContainer controllerContainer : this.queue.getConfigurationList())
        {
            if (controllerContainer == remove)
            {
                continue;
            }
            
            if (controllerContainer.getSubscribeEventList() != null)
            {
                for (final QueueComponentConfiguration.SubscribeEvent subscribeEvent : controllerContainer.getSubscribeEventList())
                {
                    if (subscribeEvent.getTopic() == null)
                    {
                        continue;
                    }
                    if (subscribeEvent.getTopic().isEmpty())
                    {
                        continue;
                    }
                    // TODO Bitoperation
                    if (subscribeEvent.getEventType() == EventType.QueuedByEventDispatcher)
                    {
                        continue;
                    }
                    if (subscribeEvent.getEventType() == EventType.PublishedByEventDispatcher)
                    {
                        continue;
                    }
                    if (subscribeEvent.getEventType() == EventType.AllByEventDispatcher)
                    {
                        continue;
                    }
                    
                    key = subscribeEvent.getTopic() + "..." + (subscribeEvent.getLdapFilter() == null ? "" : subscribeEvent.getLdapFilter());
                    
                    if (this.subscriptionIndex.containsKey(key))
                    {
                        continue;
                    }
                    this.subscriptionIndex.put(key, subscribeEvent);
                    
                } // end subscribe event loop
            }
        }
        
        if (add != null)
        {
            if (add.getSubscribeEventList() != null)
            {
                for (final QueueComponentConfiguration.SubscribeEvent subscribeEvent : add.getSubscribeEventList())
                {
                    if (subscribeEvent.getTopic() == null)
                    {
                        continue;
                    }
                    if (subscribeEvent.getTopic().isEmpty())
                    {
                        continue;
                    }
                    // TODO Bitoperation
                    if (subscribeEvent.getEventType() == EventType.QueuedByEventDispatcher)
                    {
                        continue;
                    }
                    if (subscribeEvent.getEventType() == EventType.PublishedByEventDispatcher)
                    {
                        continue;
                    }
                    if (subscribeEvent.getEventType() == EventType.AllByEventDispatcher)
                    {
                        continue;
                    }
                    
                    key = subscribeEvent.getTopic() + "..." + (subscribeEvent.getLdapFilter() == null ? "" : subscribeEvent.getLdapFilter());
                    
                    if (this.subscriptionIndex.containsKey(key))
                    {
                        continue;
                    }
                    
                    this.subscriptionIndex.put(key, subscribeEvent);
                } // end subscribe event loop
            }
        }
        
        final List<ConsumeEventHandler> consumerList = this.queue.getConsumeEventHandlerList();
        if (consumerList != null)
        {
            for (final ConsumeEventHandler eventHandler : consumerList)
            {
                this.eventHandlerIndex.put(eventHandler.getKey(), eventHandler);
            }
        }
    }
    
    public void merge()
    {
        for (final Entry<String, QueueComponentConfiguration.SubscribeEvent> entry : this.subscriptionIndex.entrySet())
        {
            if (this.eventHandlerIndex.get(entry.getKey()) == null)
            {
                final QueueComponentConfiguration.SubscribeEvent subscribeEvent = entry.getValue();
                final ConsumeEventHandler handler = new ConsumeEventHandler(this.queue.getEventDispatcher(), this.queue.getId(), entry.getKey());
                final Hashtable<String, Object> registerProperties = new Hashtable<String, Object>();
                registerProperties.put(EventConstants.EVENT_TOPIC, subscribeEvent.getTopic());
                if ((subscribeEvent.getLdapFilter() != null) && (!subscribeEvent.getLdapFilter().isEmpty()))
                {
                    registerProperties.put(EventConstants.EVENT_FILTER, subscribeEvent.getLdapFilter());
                }
                final ServiceRegistration<EventHandler> registration = this.queue.getEventDispatcher().getContext().getBundleContext().registerService(EventHandler.class, handler, registerProperties);
                handler.setRegistration(registration);
                this.queue.addConsumeEventHandler(handler);
            }
        }
        for (final Entry<String, ConsumeEventHandler> entry : this.eventHandlerIndex.entrySet())
        {
            if (this.subscriptionIndex.get(entry.getKey()) == null)
            {
                final ConsumeEventHandler handler = entry.getValue();
                if (handler.getQueueId() == null)
                {
                    continue;
                }
                if (!handler.getQueueId().equals(this.queue.getId()))
                {
                    continue;
                }
                
                final ServiceRegistration<EventHandler> registration = handler.getRegistration();
                handler.setRegistration(null);
                try
                {
                    if (registration != null)
                    {
                        registration.unregister();
                    }
                }
                catch (final Exception e)
                {
                    this.queue.log(LogService.LOG_ERROR, "Unregistration Consuming Event for queue " + this.queue.getId(), e);
                }
                this.queue.removeConsumeEventHandler(entry.getValue());
            }
        }
    }
}

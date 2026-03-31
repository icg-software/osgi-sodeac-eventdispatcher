/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import org.osgi.framework.ServiceRegistration;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventHandler;
import org.sodeac.eventdispatcher.api.IEventDispatcher;

public class ConsumeEventHandler implements EventHandler
{
    private IEventDispatcher dispatcher = null;
    private String queueId = null;
    private ServiceRegistration<EventHandler> registration = null;
    private String key = null;
    
    public ConsumeEventHandler(final IEventDispatcher dispatcher, final String queueId, final String key)
    {
        super();
        this.dispatcher = dispatcher;
        this.queueId = queueId;
        this.key = key;
    }
    
    @Override
    public void handleEvent(final Event event)
    {
        this.dispatcher.queueEvent(this.queueId, event);
    }
    
    public String getQueueId()
    {
        return this.queueId;
    }
    
    public ServiceRegistration<EventHandler> getRegistration()
    {
        return this.registration;
    }
    
    public void setRegistration(final ServiceRegistration<EventHandler> registration)
    {
        this.registration = registration;
    }
    
    public String getKey()
    {
        return this.key;
    }
    
}

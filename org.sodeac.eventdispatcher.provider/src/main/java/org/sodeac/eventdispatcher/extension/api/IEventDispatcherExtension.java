/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.extension.api;

import java.util.Map;

import org.sodeac.eventdispatcher.api.IQueueController;

public interface IEventDispatcherExtension
{
    void registerEventDispatcher(IExtensibleEventDispatcher dispatcher);
    
    void unregisterEventDispatcher(IExtensibleEventDispatcher dispatcher);
    
    void registerEventController(IExtensibleEventDispatcher dispatcher, IQueueController eventController, Map<String, ?> properties);
    
    void unregisterEventController(IExtensibleEventDispatcher dispatcher, IQueueController eventController);
    
    void registerEventQueue(IExtensibleEventDispatcher dispatcher, IExtensibleQueue extensibleQueue);
    
    void unregisterEventQueue(IExtensibleEventDispatcher dispatcher, IExtensibleQueue extensibleQueue);
    
    void registerCounter(IExtensibleEventDispatcher dispatcher, IExtensibleCounter counter);
    
    void updateCounter(IExtensibleEventDispatcher dispatcher, IExtensibleCounter counter);
    
    void unregisterCounter(IExtensibleEventDispatcher dispatcher, IExtensibleCounter counter);
    
    void registerMeter(IExtensibleEventDispatcher dispatcher, IExtensibleMeter meter);
    
    void updateMeter(IExtensibleEventDispatcher dispatcher, IExtensibleMeter meter);
    
    void unregisterMeter(IExtensibleEventDispatcher dispatcher, IExtensibleMeter meter);
    
    void registerHistogram(IExtensibleEventDispatcher dispatcher, IExtensibleHistogram histrogram);
    
    void updateHistogram(IExtensibleEventDispatcher dispatcher, IExtensibleHistogram histrogram);
    
    void unregisterHistogram(IExtensibleEventDispatcher dispatcher, IExtensibleHistogram histrogram);
    
    void registerTimer(IExtensibleEventDispatcher dispatcher, IExtensibleTimer timer);
    
    void updateTimer(IExtensibleEventDispatcher dispatcher, IExtensibleTimer timer);
    
    void unregisterTimer(IExtensibleEventDispatcher dispatcher, IExtensibleTimer timer);
    
    void registerGauge(IExtensibleEventDispatcher dispatcher, IExtensibleGauge<?> gauge);
    
    void unregisterGauge(IExtensibleEventDispatcher dispatcher, IExtensibleGauge<?> gauge);
}

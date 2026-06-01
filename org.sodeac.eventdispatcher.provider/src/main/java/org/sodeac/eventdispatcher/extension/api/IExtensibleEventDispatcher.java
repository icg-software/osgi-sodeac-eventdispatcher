/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.extension.api;

import java.util.Collection;
import java.util.Map;

import org.osgi.framework.Bundle;
import org.sodeac.eventdispatcher.api.IEventDispatcher;
import org.sodeac.eventdispatcher.api.IQueueController;
import org.sodeac.eventdispatcher.api.IQueueService;
import org.sodeac.eventdispatcher.api.QueueComponentConfiguration;

public interface IExtensibleEventDispatcher extends IEventDispatcher
{
    String getBundleId();
    
    String getBundleVersion();
    
    void registerQueueController(IQueueController queueController, Collection<QueueComponentConfiguration> controllerConfigurationList, Bundle bundle, Map<String, ?> properties);
    
    void registerQueueService(IQueueService queueService, Collection<QueueComponentConfiguration> serviceConfigurationList, Bundle bundle, Map<String, ?> properties);
    
    void unregisterQueueController(IQueueController eventController);
    
    void unregisterQueueService(IQueueService queueService);
}

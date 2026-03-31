/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.osgi.framework.Filter;
import org.osgi.framework.FrameworkUtil;
import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.IFeatureConfigurableController;
import org.sodeac.eventdispatcher.api.IOnFiredEvent;
import org.sodeac.eventdispatcher.api.IOnQueueAttach;
import org.sodeac.eventdispatcher.api.IOnQueueDetach;
import org.sodeac.eventdispatcher.api.IOnQueueSignal;
import org.sodeac.eventdispatcher.api.IOnQueuedEvent;
import org.sodeac.eventdispatcher.api.IOnQueuedEventList;
import org.sodeac.eventdispatcher.api.IOnRemovedEvent;
import org.sodeac.eventdispatcher.api.IOnTaskDone;
import org.sodeac.eventdispatcher.api.IOnTaskError;
import org.sodeac.eventdispatcher.api.IOnTaskTimeout;
import org.sodeac.eventdispatcher.api.IQueueController;
import org.sodeac.eventdispatcher.api.MetricsRequirement;
import org.sodeac.eventdispatcher.api.QueueComponentConfiguration;
import org.sodeac.xuri.ldapfilter.Attribute;
import org.sodeac.xuri.ldapfilter.AttributeLinker;
import org.sodeac.xuri.ldapfilter.IFilterItem;
import org.sodeac.xuri.ldapfilter.LDAPFilterDecodingHandler;

public class ControllerContainer
{
    public ControllerContainer(
        final EventDispatcherImpl dispatcher,
        final IQueueController queueController,
        final Map<String, ?> properties,
        final List<QueueComponentConfiguration.BoundedByQueueId> boundByIdList,
        final List<QueueComponentConfiguration.BoundedByQueueConfiguration> boundedByQueueConfigurationList,
        final List<QueueComponentConfiguration.SubscribeEvent> subscribeEventList,
        final List<QueueComponentConfiguration.ChainDispatcherRuleConfiguration> chainDispatcherRuleConfigurationList,
        final List<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration> runTaskOnQueuedInChainRuleConfigurationList)
    {
        super();
        this.boundedByQueueConfigurationList = boundedByQueueConfigurationList;
        this.boundByIdList = boundByIdList;
        this.subscribeEventList = subscribeEventList;
        this.chainDispatcherRuleConfigurationList = chainDispatcherRuleConfigurationList;
        this.runTaskOnQueuedInChainRuleConfigurationList = runTaskOnQueuedInChainRuleConfigurationList;
        this.dispatcher = dispatcher;
        this.queueController = queueController;
        this.properties = properties;
        this.createFilterObjectList();
        this.detectControllerImplementions();
    }
    
    private EventDispatcherImpl dispatcher = null;
    private volatile Map<String, ?> properties = null;
    private volatile IQueueController queueController = null;
    private List<QueueComponentConfiguration.BoundedByQueueId> boundByIdList = null;
    private List<QueueComponentConfiguration.BoundedByQueueConfiguration> boundedByQueueConfigurationList = null;
    private List<QueueComponentConfiguration.SubscribeEvent> subscribeEventList = null;
    private List<QueueComponentConfiguration.ChainDispatcherRuleConfiguration> chainDispatcherRuleConfigurationList = null;
    private List<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration> runTaskOnQueuedInChainRuleConfigurationList = null;
    
    private volatile boolean registered = false;
    
    private volatile List<ControllerFilterObjects> filterObjectList;
    private volatile Set<String> filterAttributes;
    
    private volatile boolean implementsIOnFireEvent = false;
    private volatile boolean implementsIOnTaskDone = false;
    private volatile boolean implementsIOnTaskError = false;
    private volatile boolean implementsIOnTaskTimeout = false;
    private volatile boolean implementsIOnQueueAttach = false;
    private volatile boolean implementsIOnQueueDetach = false;
    private volatile boolean implementsIOnQueueSignal = false;
    private volatile boolean implementsIOnScheduleEvent = false;
    private volatile boolean implementsIOnScheduleEventList = false;
    private volatile boolean implementsIOnRemoveEvent = false;
    
    public void detectControllerImplementions()
    {
        if (this.queueController == null)
        {
            this.implementsIOnFireEvent = false;
            this.implementsIOnTaskDone = false;
            this.implementsIOnTaskError = false;
            this.implementsIOnTaskTimeout = false;
            this.implementsIOnQueueAttach = false;
            this.implementsIOnQueueDetach = false;
            this.implementsIOnQueueSignal = false;
            this.implementsIOnScheduleEvent = false;
            this.implementsIOnScheduleEventList = false;
            this.implementsIOnRemoveEvent = false;
            this.implementsIOnTaskTimeout = false;
            return;
        }
        
        if (this.queueController instanceof IFeatureConfigurableController)
        {
            final IFeatureConfigurableController featureConfigurableController = (IFeatureConfigurableController) this.queueController;
            this.implementsIOnFireEvent = featureConfigurableController.implementsOnFiredEvent();
            this.implementsIOnTaskDone = featureConfigurableController.implementsOnTaskDone();
            this.implementsIOnTaskError = featureConfigurableController.implementsOnTaskError();
            this.implementsIOnTaskTimeout = featureConfigurableController.implementsOnTaskTimeout();
            this.implementsIOnQueueAttach = featureConfigurableController.implementsOnQueueAttach();
            this.implementsIOnQueueDetach = featureConfigurableController.implementsOnQueueDetach();
            this.implementsIOnQueueSignal = featureConfigurableController.implementsOnQueueSignal();
            this.implementsIOnScheduleEvent = featureConfigurableController.implementsOnQueuedEvent();
            this.implementsIOnScheduleEventList = featureConfigurableController.implementsOnQueuedEventList();
            this.implementsIOnRemoveEvent = featureConfigurableController.implementsOnRemovedEvent();
        }
        else
        {
            this.implementsIOnFireEvent = this.queueController instanceof IOnFiredEvent;
            this.implementsIOnTaskDone = this.queueController instanceof IOnTaskDone;
            this.implementsIOnTaskError = this.queueController instanceof IOnTaskError;
            this.implementsIOnTaskTimeout = this.queueController instanceof IOnTaskTimeout;
            this.implementsIOnQueueAttach = this.queueController instanceof IOnQueueAttach;
            this.implementsIOnQueueDetach = this.queueController instanceof IOnQueueDetach;
            this.implementsIOnQueueSignal = this.queueController instanceof IOnQueueSignal;
            this.implementsIOnScheduleEvent = this.queueController instanceof IOnQueuedEvent;
            this.implementsIOnScheduleEventList = this.queueController instanceof IOnQueuedEventList;
            this.implementsIOnRemoveEvent = this.queueController instanceof IOnRemovedEvent;
        }
    }
    
    private void createFilterObjectList()
    {
        final List<ControllerFilterObjects> list = new ArrayList<ControllerFilterObjects>();
        if (this.boundedByQueueConfigurationList != null)
        {
            for (final QueueComponentConfiguration.BoundedByQueueConfiguration boundedByQueueConfiguration : this.boundedByQueueConfigurationList)
            {
                if (boundedByQueueConfiguration.getLdapFilter() == null)
                {
                    continue;
                }
                if (boundedByQueueConfiguration.getLdapFilter().isEmpty())
                {
                    continue;
                }
                final ControllerFilterObjects controllerFilterObjects = new ControllerFilterObjects();
                controllerFilterObjects.bound = boundedByQueueConfiguration;
                controllerFilterObjects.filterExpression = boundedByQueueConfiguration.getLdapFilter();
                
                try
                {
                    controllerFilterObjects.filter = FrameworkUtil.createFilter(controllerFilterObjects.filterExpression);
                    
                    final LinkedList<IFilterItem> discoverLDAPItem = new LinkedList<IFilterItem>();
                    IFilterItem filter = LDAPFilterDecodingHandler.getInstance().decodeFromString(controllerFilterObjects.filterExpression);
                    
                    discoverLDAPItem.addLast(filter);
                    
                    while (!discoverLDAPItem.isEmpty())
                    {
                        filter = discoverLDAPItem.removeFirst();
                        
                        if (filter instanceof Attribute)
                        {
                            controllerFilterObjects.attributes.add(((Attribute) filter).getName());
                        }
                        else if (filter instanceof AttributeLinker)
                        {
                            discoverLDAPItem.addAll(((AttributeLinker) filter).getLinkedItemList());
                        }
                    }
                    
                    list.add(controllerFilterObjects);
                }
                catch (final Exception e)
                {
                    this.dispatcher.log(LogService.LOG_ERROR, "parse bounded queue configuration " + boundedByQueueConfiguration.getLdapFilter(), e);
                }
            }
        }
        this.filterObjectList = list;
        this.filterAttributes = new HashSet<String>();
        for (final ControllerFilterObjects controllerFilterObjects : this.filterObjectList)
        {
            if (controllerFilterObjects.attributes != null)
            {
                for (final String attribute : controllerFilterObjects.attributes)
                {
                    this.filterAttributes.add(attribute);
                }
            }
        }
    }
    
    public Map<String, ?> getProperties()
    {
        return this.properties;
    }
    
    public IQueueController getQueueController()
    {
        return this.queueController;
    }
    
    public boolean isRegistered()
    {
        return this.registered;
    }
    
    public void setRegistered(final boolean registered)
    {
        this.registered = registered;
    }
    
    public List<QueueComponentConfiguration.BoundedByQueueConfiguration> getBoundedByQueueConfigurationList()
    {
        return this.boundedByQueueConfigurationList;
    }
    
    public List<QueueComponentConfiguration.BoundedByQueueId> getBoundByIdList()
    {
        return this.boundByIdList;
    }
    
    public List<QueueComponentConfiguration.SubscribeEvent> getSubscribeEventList()
    {
        return this.subscribeEventList;
    }
    
    public List<ControllerFilterObjects> getFilterObjectList()
    {
        return this.filterObjectList;
    }
    
    public Set<String> getFilterAttributeSet()
    {
        return this.filterAttributes;
    }
    
    public boolean isDisableQueueMetrics()
    {
        int countPreferMetrics = 0;
        int countPreferNoMetrics = 0;
        if (this.boundByIdList != null)
        {
            for (final QueueComponentConfiguration.BoundedByQueueId boundedById : this.boundByIdList)
            {
                if (boundedById.getQueueMetricsRequirement() == MetricsRequirement.RequireMetrics)
                {
                    return false;
                }
                if (boundedById.getQueueMetricsRequirement() == MetricsRequirement.PreferMetrics)
                {
                    countPreferMetrics++;
                }
                else if (boundedById.getQueueMetricsRequirement() == MetricsRequirement.PreferNoMetrics)
                {
                    countPreferNoMetrics++;
                }
            }
        }
        if (this.boundedByQueueConfigurationList != null)
        {
            for (final QueueComponentConfiguration.BoundedByQueueConfiguration boundedByConfiguration : this.boundedByQueueConfigurationList)
            {
                if (boundedByConfiguration.getQueueMetricsRequirement() == MetricsRequirement.RequireMetrics)
                {
                    return false;
                }
                if (boundedByConfiguration.getQueueMetricsRequirement() == MetricsRequirement.PreferMetrics)
                {
                    countPreferMetrics++;
                }
                else if (boundedByConfiguration.getQueueMetricsRequirement() == MetricsRequirement.PreferNoMetrics)
                {
                    countPreferNoMetrics++;
                }
            }
        }
        return countPreferNoMetrics > countPreferMetrics;
    }
    
    public void clean()
    {
        this.dispatcher = null;
        this.properties = null;
        this.queueController = null;
        this.boundByIdList = null;
        this.boundedByQueueConfigurationList = null;
        this.subscribeEventList = null;
        this.filterObjectList = null;
        this.filterAttributes = null;
    }
    
    public class ControllerFilterObjects
    {
        QueueComponentConfiguration.BoundedByQueueConfiguration bound = null;
        String filterExpression = null;
        Filter filter = null;
        Set<String> attributes = new HashSet<String>();
    }
    
    public boolean isImplementingIOnFireEvent()
    {
        return this.implementsIOnFireEvent;
    }
    
    public boolean isImplementingIOnTaskDone()
    {
        return this.implementsIOnTaskDone;
    }
    
    public boolean isImplementingIOnTaskError()
    {
        return this.implementsIOnTaskError;
    }
    
    public boolean isImplementingIOnQueueAttach()
    {
        return this.implementsIOnQueueAttach;
    }
    
    public boolean isImplementingIOnQueueDetach()
    {
        return this.implementsIOnQueueDetach;
    }
    
    public boolean isImplementingIOnQueueSignal()
    {
        return this.implementsIOnQueueSignal;
    }
    
    public boolean isImplementingIOnScheduleEvent()
    {
        return this.implementsIOnScheduleEvent;
    }
    
    public boolean isImplementingIOnScheduleEventList()
    {
        return this.implementsIOnScheduleEventList;
    }
    
    public boolean isImplementingIOnRemoveEvent()
    {
        return this.implementsIOnRemoveEvent;
    }
    
    public boolean isImplementingIOnTaskTimeout()
    {
        return this.implementsIOnTaskTimeout;
    }
    
    public List<QueueComponentConfiguration.ChainDispatcherRuleConfiguration> getChainDispatcherRuleConfigurationList()
    {
        return this.chainDispatcherRuleConfigurationList;
    }
    
    public List<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration> getRunTaskOnQueuedInChainRuleConfigurationList()
    {
        return this.runTaskOnQueuedInChainRuleConfigurationList;
    }
    
}

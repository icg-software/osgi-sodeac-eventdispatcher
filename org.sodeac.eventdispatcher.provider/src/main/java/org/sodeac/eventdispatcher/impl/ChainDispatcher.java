/*******************************************************************************
 * Copyright (c) 2019 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicLong;

import org.sodeac.eventdispatcher.api.QueueComponentConfiguration;
import org.sodeac.multichainlist.LinkageDefinition;
import org.sodeac.multichainlist.Linker;
import org.sodeac.multichainlist.LinkerBuilder;

/**
 * ChainDispatcher is a kind of cached linker factory. The combination of
 * applied chaindispatcherrules ist the key.
 *
 * @author Sebastian Palarus
 */
public class ChainDispatcher
{
    private QueueImpl queue = null;
    private volatile List<ConfigurationContainer> configurationContainerList = null;
    private volatile Map<String, Linker<QueuedEventImpl>> linkerCache = null;
    
    public ChainDispatcher(final QueueImpl queue)
    {
        super();
        this.queue = queue;
        this.configurationContainerList = new ArrayList<ConfigurationContainer>();
        this.linkerCache = new HashMap<String, Linker<QueuedEventImpl>>();
    }
    
    public void reset()
    {
        
        final List<ConfigurationContainer> newConfigurationContainerList = new ArrayList<ConfigurationContainer>();
        
        final AtomicLong sequenceGenerator = new AtomicLong(1);
        for (final ControllerContainer controllerContainer : this.queue.getConfigurationList())
        {
            if (controllerContainer.getChainDispatcherRuleConfigurationList() == null)
            {
                continue;
            }
            
            for (final QueueComponentConfiguration.ChainDispatcherRuleConfiguration chainDispatcherRuleConfiguration : controllerContainer.getChainDispatcherRuleConfigurationList())
            {
                if (this.queue.ruleIsDisabled(chainDispatcherRuleConfiguration.getRuleId()))
                {
                    continue;
                }
                final ConfigurationContainer configurationContainer = new ConfigurationContainer();
                configurationContainer.sequence = sequenceGenerator.getAndIncrement();
                configurationContainer.chainDispatcherRuleConfiguration = chainDispatcherRuleConfiguration;
                newConfigurationContainerList.add(configurationContainer);
            }
        }
        
        this.configurationContainerList = newConfigurationContainerList;
        this.linkerCache = new HashMap<String, Linker<QueuedEventImpl>>();
    }
    
    public Linker<QueuedEventImpl> getLinker(final QueuedEventImpl event)
    {
        if (this.configurationContainerList.isEmpty())
        {
            return this.queue.eventQueue.defaultLinker();
        }
        
        final StringBuilder key = new StringBuilder();
        
        for (final ConfigurationContainer configurationContainer : this.configurationContainerList)
        {
            
            if (configurationContainer.chainDispatcherRuleConfiguration.getEventPredicate() != null)
            {
                if (!configurationContainer.chainDispatcherRuleConfiguration.getEventPredicate().test(event.getEvent()))
                {
                    configurationContainer.predicateResult = false;
                    continue;
                }
            }
            
            configurationContainer.predicateResult = true;
            
            key.append(configurationContainer.sequence + ".");
        }
        
        if (key.length() == 0)
        {
            return this.linkerCache.get(key.toString());
        }
        
        if (this.linkerCache.get(key.toString()) != null)
        {
            return this.linkerCache.get(key.toString());
        }
        
        final Map<String, String> linkageMap = new HashMap<String, String>();
        
        for (final ConfigurationContainer configurationContainer : this.configurationContainerList)
        {
            if (!configurationContainer.predicateResult)
            {
                continue;
            }
            
            if (configurationContainer.chainDispatcherRuleConfiguration.getLinksToAdd() != null)
            {
                final Linker<QueuedEventImpl> linker = configurationContainer.chainDispatcherRuleConfiguration.getLinksToAdd().build(this.queue.eventQueue);
                final Linker<QueuedEventImpl>.LinkageDefinitionContainer linkageDefinitionContainer = linker.getLinkageDefinitionContainer();
                for (final LinkageDefinition<QueuedEventImpl> linkageDefinitionToAdd : linkageDefinitionContainer.getLinkageDefinitionList())
                {
                    linkageMap.put(linkageDefinitionToAdd.getChainName(), linkageDefinitionToAdd.getPartition().getName());
                }
            }
            if (configurationContainer.chainDispatcherRuleConfiguration.getLinksToRemove() != null)
            {
                final Linker<QueuedEventImpl> linker = configurationContainer.chainDispatcherRuleConfiguration.getLinksToAdd().build(this.queue.eventQueue);
                final Linker<QueuedEventImpl>.LinkageDefinitionContainer linkageDefinitionContainer = linker.getLinkageDefinitionContainer();
                for (final LinkageDefinition<QueuedEventImpl> linkageDefinitionToAdd : linkageDefinitionContainer.getLinkageDefinitionList())
                {
                    linkageMap.remove(linkageDefinitionToAdd.getChainName());
                }
            }
        }
        
        final Map<String, Linker<QueuedEventImpl>> newLinkerCache = new HashMap<String, Linker<QueuedEventImpl>>(this.linkerCache);
        try
        {
            if (linkageMap.isEmpty())
            {
                newLinkerCache.put(key.toString(), this.queue.eventQueue.defaultLinker());
                return this.queue.eventQueue.defaultLinker();
            }
            
            final LinkerBuilder builder = LinkerBuilder.newBuilder();
            for (final Entry<String, String> entry : linkageMap.entrySet())
            {
                builder.inPartition(entry.getValue()).linkIntoChain(entry.getKey());
            }
            
            final Linker<QueuedEventImpl> linker = builder.build(this.queue.eventQueue);
            newLinkerCache.put(key.toString(), linker);
            return linker;
        }
        finally
        {
            this.linkerCache = newLinkerCache;
            key.setLength(0);
            key.trimToSize(); // help gc
        }
    }
    
    private class ConfigurationContainer
    {
        private long sequence;
        private QueueComponentConfiguration.ChainDispatcherRuleConfiguration chainDispatcherRuleConfiguration;
        private boolean predicateResult = false;
        
    }
}

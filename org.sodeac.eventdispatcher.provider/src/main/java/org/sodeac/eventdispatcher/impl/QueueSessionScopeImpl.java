/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.osgi.framework.Filter;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueChildScope;

public class QueueSessionScopeImpl extends QueueImpl implements IQueueChildScope
{
    private final UUID scopeId;
    private UUID parentScopeId;
    private String scopeName = null;
    private boolean adoptContoller = false;
    private boolean adoptServices = false;
    
    protected QueueSessionScopeImpl(final UUID scopeId, final UUID parentScopeId, final QueueImpl parent, final String scopeName, final boolean adoptContoller, final boolean adoptServices, final Map<String, Object> configurationProperties,
        final Map<String, Object> stateProperties)
    {
        super(parent.getId() + "." + scopeId.toString(), (EventDispatcherImpl) parent.getDispatcher(), parent.isMetricsEnabled(), null, null, configurationProperties, stateProperties);
        
        super.parent = parent;
        this.scopeName = scopeName;
        this.adoptContoller = adoptContoller;
        this.adoptServices = adoptServices;
        this.scopeId = scopeId;
        this.parentScopeId = parentScopeId;
        super.queueId = parent.getId() + "." + this.scopeId;
    }
    
    @Override
    public IQueue getGlobalScope()
    {
        return this.parent;
    }
    
    @Override
    public UUID getScopeId()
    {
        return this.scopeId;
    }
    
    protected UUID getParentScopeId()
    {
        return this.parentScopeId;
    }
    
    protected void unlinkFromParent()
    {
        this.parentScopeId = null;
    }
    
    @Override
    public IQueueChildScope getParentScope()
    {
        return this.parentScopeId == null ? null : this.parent.getChildScope(this.parentScopeId);
    }
    
    @Override
    public List<IQueueChildScope> getChildScopes()
    {
        if (this.parentScopeId == null)
        {
            return Collections.unmodifiableList(new ArrayList<IQueueChildScope>());
        }
        return this.parent.getChildSessionScopes(this.parentScopeId);
    }
    
    @Override
    public String getScopeName()
    {
        return this.scopeName;
    }
    
    public boolean isAdoptContoller()
    {
        return this.adoptContoller;
    }
    
    public boolean isAdoptServices()
    {
        return this.adoptServices;
    }
    
    @Override
    public void dispose()
    {
        super.dispose();
    }
    
    public IQueueChildScope createScope(final String scopeName, final Map<String, Object> configurationProperties, final Map<String, Object> stateProperties)
    {
        return null; // TODO
    }
    
    @Override
    public List<IQueueChildScope> getChildScopes(final Filter filter)
    {
        return null; // TODO
    }
    
}

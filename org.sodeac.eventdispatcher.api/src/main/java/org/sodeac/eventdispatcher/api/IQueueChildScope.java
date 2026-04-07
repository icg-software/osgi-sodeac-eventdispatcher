/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.api;

import java.util.Map;
import java.util.UUID;

/**
 * API for a special scope in sessions event-queues. Session Scopes has a
 * private event queue, task queue and propertyblock
 *
 * @author Sebastian Palarus
 */
public interface IQueueChildScope extends IQueue
{
    
    /**
     * getter for scope id. ScopeId is unique key (by global session) addressed this
     * scope
     *
     * @return scope id
     */
    UUID getScopeId();
    
    /**
     * getter for parent scope, if exists. The parent scope is defined by virtual
     * tree structure
     *
     * @return parentScope or null
     */
    IQueueChildScope getParentScope();
    
    /**
     * getter for scope name
     *
     * @return human readable name of this scope (or null if nut defined)
     */
    String getScopeName();
    
    /**
     * dispose this scope and remove it from global scope
     */
    void dispose();
    
    /**
     * creates a {@link IQueueChildScope} in global scope ({@link IQueue}) with this
     * scope as parent scope.
     *
     * @param scopeId                 unique id of scope (unique by queue) or null
     *                                for auto-generation
     * @param scopeName               human readable name of scope (nullable)
     * @param configurationProperties blue print for configuration propertyblock of
     *                                new scope (nullable)
     * @param stateProperties         blue print for state propertyblock of new
     *                                scope (nullable)
     *
     * @return new scope, or null, if scope already exists
     */
    default IQueueChildScope createChildScope(final UUID scopeId, final String scopeName, final Map<String, Object> configurationProperties, final Map<String, Object> stateProperties)
    {
        return getGlobalScope().createChildScope(scopeId, scopeName, this, configurationProperties, stateProperties, false, false);
    }
    
}

/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

public class QueueBindingModifyFlags
{
    private boolean globalSet = false;
    private boolean globalAdd = false;
    private boolean globalRemove = false;
    private boolean scopeSet = false;
    private boolean scopeAdd = false;
    private boolean scopeRemove = false;
    
    public void reset()
    {
        this.globalSet = false;
        this.globalAdd = false;
        this.globalRemove = false;
        this.scopeSet = false;
        this.scopeAdd = false;
        this.scopeRemove = false;
    }
    
    public boolean isGlobalSet()
    {
        return this.globalSet;
    }
    
    public void setGlobalSet(final boolean globalSet)
    {
        this.globalSet = globalSet;
    }
    
    public boolean isGlobalAdd()
    {
        return this.globalAdd;
    }
    
    public void setGlobalAdd(final boolean globalAdd)
    {
        this.globalAdd = globalAdd;
    }
    
    public boolean isGlobalRemove()
    {
        return this.globalRemove;
    }
    
    public void setGlobalRemove(final boolean globalRemove)
    {
        this.globalRemove = globalRemove;
    }
    
    public boolean isScopeSet()
    {
        return this.scopeSet;
    }
    
    public void setScopeSet(final boolean scopeSet)
    {
        this.scopeSet = scopeSet;
    }
    
    public boolean isScopeAdd()
    {
        return this.scopeAdd;
    }
    
    public void setScopeAdd(final boolean scopeAdd)
    {
        this.scopeAdd = scopeAdd;
    }
    
    public boolean isScopeRemove()
    {
        return this.scopeRemove;
    }
    
    public void setScopeRemove(final boolean scopeRemove)
    {
        this.scopeRemove = scopeRemove;
    }
}

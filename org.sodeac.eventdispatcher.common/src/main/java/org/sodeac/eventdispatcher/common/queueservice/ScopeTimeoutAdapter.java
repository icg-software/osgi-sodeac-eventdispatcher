package org.sodeac.eventdispatcher.common.queueservice;

import java.util.concurrent.TimeUnit;

import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueChildScope;
import org.sodeac.eventdispatcher.api.ITaskControl;

public class ScopeTimeoutAdapter extends TimeOutServiceAdapter
{
    public ScopeTimeoutAdapter(final long timeOut)
    {
        super(timeOut);
    }
    
    public ScopeTimeoutAdapter(final long timeOut, final TimeUnit unit)
    {
        super(timeOut, unit);
    }
    
    @Override
    public void onTimeout(final IQueue queue, final IPropertyBlock propertyBlock, final ITaskControl taskControl)
    {
        ((IQueueChildScope) queue).dispose();
    }
    
}

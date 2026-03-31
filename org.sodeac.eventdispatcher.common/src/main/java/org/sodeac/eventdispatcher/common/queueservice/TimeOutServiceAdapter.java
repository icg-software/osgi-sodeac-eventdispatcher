package org.sodeac.eventdispatcher.common.queueservice;

import java.util.concurrent.TimeUnit;

import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.ITaskControl;

public abstract class TimeOutServiceAdapter
{
    public TimeOutServiceAdapter(final long timeOut)
    {
        super();
        this.lastHeartBeat = System.currentTimeMillis();
        this.timeOut = timeOut;
    }
    
    public TimeOutServiceAdapter(final long timeOut, TimeUnit unit)
    {
        super();
        if (unit == null)
        {
            unit = TimeUnit.MILLISECONDS;
        }
        this.lastHeartBeat = System.currentTimeMillis();
        this.timeOut = unit.toMillis(timeOut);
    }
    
    private long lastHeartBeat;
    private final long timeOut;
    
    public long getLastHeartBeatTimeStamp()
    {
        return this.lastHeartBeat;
    }
    
    public void heartBeat()
    {
        this.lastHeartBeat = System.currentTimeMillis();
    }
    
    public long getTimeOutValue()
    {
        return this.timeOut;
    }
    
    public long calculateNextTimeOutTimestamp()
    {
        return this.lastHeartBeat + this.timeOut;
    }
    
    public abstract void onTimeout(IQueue queue, IPropertyBlock propertyBlock, ITaskControl taskControl);
}

/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import org.sodeac.eventdispatcher.api.IMeter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMeter;
import org.sodeac.eventdispatcher.extension.api.IExtensibleMetrics;

import com.codahale.metrics.Meter;

public class MeterImpl implements IMeter, IExtensibleMeter
{
    
    private Meter meter = null;
    private final String key;
    private final String name;
    private final MetricImpl metrics;
    
    public MeterImpl(final Meter meter, final String key, final String name, final MetricImpl metric)
    {
        super();
        this.meter = meter;
        
        this.key = key;
        this.name = name;
        this.metrics = metric;
    }
    
    @Override
    public void mark()
    {
        if (this.meter != null)
        {
            this.meter.mark();
            this.metrics.updateMeter(this);
        }
    }
    
    @Override
    public void mark(final long n)
    {
        if (this.meter != null)
        {
            this.meter.mark(n);
            this.metrics.updateMeter(this);
        }
    }
    
    @Override
    public long getCount()
    {
        if (this.meter == null)
        {
            return 0L;
        }
        return this.meter.getCount();
    }
    
    @Override
    public double getMeanRate()
    {
        if (this.meter == null)
        {
            return 0.0;
        }
        return this.meter.getMeanRate();
    }
    
    @Override
    public double getOneMinuteRate()
    {
        if (this.meter == null)
        {
            return 0.0;
        }
        return this.meter.getOneMinuteRate();
    }
    
    @Override
    public double getFiveMinuteRate()
    {
        if (this.meter == null)
        {
            return 0.0;
        }
        return this.meter.getFiveMinuteRate();
    }
    
    @Override
    public double getFifteenMinuteRate()
    {
        if (this.meter == null)
        {
            return 0.0;
        }
        return this.meter.getFifteenMinuteRate();
    }
    
    @Override
    public String getKey()
    {
        return this.key;
    }
    
    @Override
    public IExtensibleMetrics getMetrics()
    {
        return this.metrics;
    }
    
    @Override
    public String getName()
    {
        return this.name;
    }
    
}

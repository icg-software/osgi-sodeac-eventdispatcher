/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.extension.jmx;

public interface TimerMBean
{
    String getName();
    
    String getKey();
    
    long getCount();
    
    double getMeanRate();
    
    double getOneMinuteRate();
    
    double getFiveMinuteRate();
    
    double getFifteenMinuteRate();
    
    double getValue(double quantile);
    
    // TODO ??? public long[] getValues();
    int size();
    
    double getMedian();
    
    double get75thPercentile();
    
    double get95thPercentile();
    
    double get98thPercentile();
    
    double get99thPercentile();
    
    double get999thPercentile();
    
    long getMax();
    
    double getMean();
    
    long getMin();
}

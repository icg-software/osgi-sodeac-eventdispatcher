/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.common;

import java.util.Map;

import org.osgi.service.component.ComponentContext;
import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.IPropertyBlock;

public class CommonEventDispatcherHelper
{
    public static boolean getSwitchFromProperty(final Map<String, ?> properties, final String key, final String switchName)
    {
        if (properties == null)
        {
            return false;
        }
        final Object value = properties.get(key);
        if (value == null)
        {
            return false;
        }
        final String stringValue = value.toString();
        if (stringValue == null)
        {
            return false;
        }
        if (stringValue.equalsIgnoreCase(switchName))
        {
            return true;
        }
        if (stringValue.toLowerCase().startsWith(switchName.toLowerCase() + "+"))
        {
            return true;
        }
        if (stringValue.toLowerCase().endsWith("+" + switchName.toLowerCase()))
        {
            return true;
        }
        return stringValue.toLowerCase().indexOf("+" + switchName.toLowerCase() + "+") > -1;
    }
    
    public static boolean getSwitchFromPropertyBlock(final IPropertyBlock properties, final String key, final String switchName)
    {
        if (properties == null)
        {
            return false;
        }
        final Object value = properties.getProperty(key);
        if (value == null)
        {
            return false;
        }
        final String stringValue = value.toString();
        if (stringValue == null)
        {
            return false;
        }
        if (stringValue.equalsIgnoreCase(switchName))
        {
            return true;
        }
        if (stringValue.toLowerCase().startsWith(switchName.toLowerCase() + "+"))
        {
            return true;
        }
        if (stringValue.toLowerCase().endsWith("+" + switchName.toLowerCase()))
        {
            return true;
        }
        return stringValue.toLowerCase().indexOf("+" + switchName.toLowerCase() + "+") > -1;
    }
    
    public static void log(final ComponentContext context, final LogService logService, final int logServiceLevel, final String logMessage, final Throwable e)
    {
        
        try
        {
            if (logService != null)
            {
                logService.log(context == null ? null : context.getServiceReference(), logServiceLevel, logMessage, e);
            }
            else
            {
                if (logServiceLevel == LogService.LOG_ERROR)
                {
                    System.err.println(logMessage);
                }
                if (e != null)
                {
                    e.printStackTrace();
                }
            }
        }
        catch (final Exception ie)
        {
            ie.printStackTrace();
        }
    }
}

/*******************************************************************************
 * Copyright (c) 2018 Sebastian Palarus All rights reserved. This program and
 * the accompanying materials are made available under the terms of the Eclipse
 * Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html Contributors: Sebastian Palarus -
 * initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.api;

/**
 * @author Sebastian Palarus
 */
public class QueueIsFullException extends IllegalStateException
{
    
    /**
     *
     */
    private static final long serialVersionUID = -5515576205080660949L;
    
    private final String queueId;
    private final int limit;
    
    public QueueIsFullException(final String queueId, final int limit)
    {
        super();
        this.queueId = queueId;
        this.limit = limit;
    }
    
    public QueueIsFullException(final String queueId, final int limit, final String message, final Throwable cause)
    {
        super(message, cause);
        this.queueId = queueId;
        this.limit = limit;
    }
    
    public QueueIsFullException(final String queueId, final int limit, final String s)
    {
        super(s);
        this.queueId = queueId;
        this.limit = limit;
    }
    
    public QueueIsFullException(final String queueId, final int limit, final Throwable cause)
    {
        super(cause);
        this.queueId = queueId;
        this.limit = limit;
    }
    
    public String getQueueId()
    {
        return this.queueId;
    }
    
    public int getLimit()
    {
        return this.limit;
    }
    
}

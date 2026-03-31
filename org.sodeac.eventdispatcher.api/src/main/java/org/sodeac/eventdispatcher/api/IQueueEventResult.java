/*******************************************************************************
 * Copyright (c) 2017, 2018 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.api;

import java.util.List;

/**
 * This object inform invoker of
 * {@link IQueue#queueEvent(org.osgi.service.event.Event)} (or related) about
 * state of queueing The implementation {@link IOnQueuedEvent} /
 * {@link IOnQueuedEventList} has confirm process queued event, if it is in
 * charge of this event type
 *
 * @author Sebastian Palarus
 */
public interface IQueueEventResult
{
    /**
     * marks event(s) as qeueued
     */
    void markQueued();
    
    /**
     * Getter for queued-state. This mark is only set, if a controller of type
     * {@link IOnQueuedEvent} or {@link IOnQueuedEventList} marks queued event !
     *
     * @return true, if {@link IOnQueuedEvent} / {@link IOnQueuedEventList}
     *         successfully processed queued event, otherwise false
     */
    boolean isQeueued();
    
    /**
     * publish an error
     *
     * @param throwable
     */
    void addError(Throwable throwable);
    
    /**
     * return schedule result contains errors
     *
     * @return true if scheduler or worker published an error, otherwise false,
     */
    boolean hasErrors();
    
    /**
     * returns all published errors
     *
     * @return all published errors
     */
    List<Throwable> getErrorList();
    
    /**
     * getter for detailResultObject
     *
     * @return detailResultObject
     */
    Object getDetailResultObject();
    
    /**
     * setter for detailResultObject
     *
     * @param detailResultObject notify object for invoker
     */
    void setDetailResultObject(Object detailResultObject);
    
    /**
     * return all published detail result objects
     *
     * @return a list of published detail result object
     */
    List<Object> getDetailResultObjectList();
    
    /**
     * publish a new detail result object
     *
     * @param detailResultObject detail result object (appends to
     *                           detailResultObjectList)
     */
    void addDetailResultObjectList(Object detailResultObject);
    
    /**
     * Returns if this object is an dummy object (add event by queueEvent and not by
     * queueEventWithResult)
     *
     * @return true, if this object is an dummy object , otherwise false
     */
    default boolean isDummy()
    {
        return false;
    }
}

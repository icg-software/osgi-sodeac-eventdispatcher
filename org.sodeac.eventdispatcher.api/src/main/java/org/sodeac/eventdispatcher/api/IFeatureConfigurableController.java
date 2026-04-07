/*******************************************************************************
 * Copyright (c) 2018, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.api;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import org.osgi.service.event.Event;
import org.sodeac.multichainlist.Snapshot;

public interface IFeatureConfigurableController extends
    IQueueController,
    IOnFiredEvent,
    IOnTaskDone,
    IOnTaskError,
    IOnTaskTimeout,
    IOnQueueAttach,
    IOnQueueDetach,
    IOnQueueSignal,
    IOnQueuedEvent,
    IOnQueuedEventList,
    IOnRemovedEvent
{
    
    default boolean implementsOnQueuedEventList()
    {
        return implementsControllerMethod("onQueuedEventList", Void.TYPE, Snapshot.class, List.class);
    }
    
    default boolean implementsOnQueuedEvent()
    {
        return implementsControllerMethod("onQueuedEvent", Void.TYPE, IQueuedEvent.class);
    }
    
    default boolean implementsOnQueueSignal()
    {
        return implementsControllerMethod("onQueueSignal", Void.TYPE, IQueue.class, String.class);
    }
    
    default boolean implementsOnQueueDetach()
    {
        return implementsControllerMethod("onQueueDetach", Void.TYPE, IQueue.class);
    }
    
    default boolean implementsOnQueueAttach()
    {
        return implementsControllerMethod("onQueueAttach", Void.TYPE, IQueue.class);
    }
    
    default boolean implementsOnTaskError()
    {
        return implementsControllerMethod("onTaskError", Void.TYPE, IQueue.class, IQueueTask.class, Throwable.class);
    }
    
    default boolean implementsOnTaskDone()
    {
        return implementsControllerMethod("onTaskDone", Void.TYPE, IQueue.class, IQueueTask.class);
    }
    
    default boolean implementsOnTaskTimeout()
    {
        return implementsControllerMethod("onTaskTimeout", Void.TYPE, IQueue.class, IQueueTask.class);
    }
    
    default boolean implementsOnFiredEvent()
    {
        return implementsControllerMethod("onFiredEvent", Void.TYPE, Event.class, IQueue.class);
    }
    
    default boolean implementsOnRemovedEvent()
    {
        return implementsControllerMethod("onRemovedEvent", Void.TYPE, IQueuedEvent.class);
    }
    
    @Override
    default void onQueuedEventList(final IQueue queue, final Snapshot<IQueuedEvent> newEvents)
    { }
    
    @Override
    default void onQueuedEvent(final IQueuedEvent event)
    { }
    
    @Override
    default void onQueueSignal(final IQueue queue, final String signal)
    { }
    
    @Override
    default void onQueueDetach(final IQueue queue)
    { }
    
    @Override
    default void onQueueAttach(final IQueue queue)
    { }
    
    @Override
    default void onTaskError(final IQueue queue, final IQueueTask task, final Throwable throwable)
    { }
    
    @Override
    default void onTaskDone(final IQueue queue, final IQueueTask task)
    { }
    
    @Override
    default void onTaskTimeout(final IQueue queue, final IQueueTask task)
    { }
    
    @Override
    default void onFiredEvent(final Event event, final IQueue queue)
    { }
    
    @Override
    default void onRemovedEvent(final IQueuedEvent event)
    { }
    
    default boolean implementsControllerMethod(final String name, final Class<?> returnType, final Class<?>... parameterTypes)
    {
        Class<?> clazz = this.getClass();
        while (clazz != null)
        {
            try
            {
                final Method m = clazz.getDeclaredMethod(name, parameterTypes);
                if ((m != null) && (m.getReturnType() == returnType) && (m.getModifiers() == Modifier.PUBLIC))
                {
                    return true;
                }
            }
            catch (final NoSuchMethodException e)
            {
            }
            clazz = clazz.getSuperclass();
        }
        return false;
    }
    
}

/*******************************************************************************
 * Copyright (c) 2017, 2019 Sebastian Palarus All rights reserved. This program
 * and the accompanying materials are made available under the terms of the
 * Eclipse Public License v2.0 which accompanies this distribution, and is
 * available at http://www.eclipse.org/legal/epl-v20.html Contributors:
 * Sebastian Palarus - initial API and implementation
 *******************************************************************************/
package org.sodeac.eventdispatcher.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock;
import java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock;

import org.osgi.framework.Bundle;
import org.osgi.framework.Constants;
import org.osgi.framework.InvalidSyntaxException;
import org.osgi.framework.ServiceReference;
import org.osgi.framework.ServiceRegistration;
import org.osgi.service.component.ComponentContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;
import org.osgi.service.log.LogService;
import org.sodeac.eventdispatcher.api.EventDispatcherConstants;
import org.sodeac.eventdispatcher.api.EventType;
import org.sodeac.eventdispatcher.api.ICounter;
import org.sodeac.eventdispatcher.api.IEventDispatcher;
import org.sodeac.eventdispatcher.api.IMetrics;
import org.sodeac.eventdispatcher.api.IOnQueueDetach;
import org.sodeac.eventdispatcher.api.IOnTaskStop;
import org.sodeac.eventdispatcher.api.IOnTaskTimeout;
import org.sodeac.eventdispatcher.api.IPropertyBlock;
import org.sodeac.eventdispatcher.api.IQueue;
import org.sodeac.eventdispatcher.api.IQueueChildScope;
import org.sodeac.eventdispatcher.api.IQueueController;
import org.sodeac.eventdispatcher.api.IQueueEventResult;
import org.sodeac.eventdispatcher.api.IQueueService;
import org.sodeac.eventdispatcher.api.IQueueTask;
import org.sodeac.eventdispatcher.api.ITimer;
import org.sodeac.eventdispatcher.api.MetricsRequirement;
import org.sodeac.eventdispatcher.api.QueueComponentConfiguration;
import org.sodeac.eventdispatcher.api.QueueComponentConfiguration.BoundedByQueueConfiguration;
import org.sodeac.eventdispatcher.api.QueueComponentConfiguration.BoundedByQueueId;
import org.sodeac.eventdispatcher.api.QueueNotFoundException;
import org.sodeac.eventdispatcher.extension.api.IEventDispatcherExtension;
import org.sodeac.eventdispatcher.extension.api.IExtensibleEventDispatcher;

import com.codahale.metrics.MetricRegistry;

@Component(name = "EventDispatcherProvider", service = IEventDispatcher.class, factory = EventDispatcherConstants.EVENTDISPATCHER_SERVICE_FACTORY_ID)
public class EventDispatcherImpl implements IEventDispatcher, IExtensibleEventDispatcher
{
    private final Map<String, QueueImpl> queueIndex;
    private final ReentrantReadWriteLock queueIndexLock;
    private final ReadLock queueIndexReadLock;
    private final WriteLock queueIndexWriteLock;
    
    private final ReentrantReadWriteLock osgiLifecycleLock;
    private final ReadLock osgiLifecycleReadLock;
    private final WriteLock osgiLifecycleWriteLock;
    
    private LinkedList<QueueWorker> workerPool;
    private final ReentrantReadWriteLock workerPoolLock;
    private final ReadLock workerPoolReadLock;
    private final WriteLock workerPoolWriteLock;
    
    private DispatcherGuardian dispatcherGuardian;
    private SpooledQueueWorkerScheduler spooledQueueWorkerScheduler;
    
    private List<ControllerContainer> controllerList = null;
    private Map<IQueueController, ControllerContainer> controllerDetachIndex = null;
    private List<ScheduledController> controllerListScheduled = null;
    private final ReentrantReadWriteLock controllerListLock;
    private final ReadLock controllerListReadLock;
    private final WriteLock controllerListWriteLock;
    
    private List<ServiceContainer> serviceList = null;
    private Map<IQueueService, ServiceContainer> serviceDetachIndex = null;
    private List<ScheduledService> serviceListScheduled = null;
    private final ReentrantReadWriteLock serviceListLock;
    private final ReadLock serviceListReadLock;
    private final WriteLock serviceListWriteLock;
    
    private final PropertyBlockImpl propertyBlock;
    
    private String id = null;
    
    private volatile ComponentContext context = null;
    private volatile boolean activated = false;
    
    @Reference(cardinality = ReferenceCardinality.OPTIONAL, policy = ReferencePolicy.DYNAMIC)
    protected volatile LogService logService = null;
    
    @Reference(cardinality = ReferenceCardinality.MANDATORY, policy = ReferencePolicy.STATIC)
    protected volatile EventAdmin eventAdmin;
    
    protected volatile MetricRegistry metricRegistry = new MetricRegistry();
    private final List<ServiceRegistration<?>> registrationList = new ArrayList<ServiceRegistration<?>>();
    
    private volatile MetricImpl metrics = null;
    
    private List<IEventDispatcherExtension> extensionList = null;
    private List<IEventDispatcherExtension> extensionListScheduled = null;
    private ReentrantReadWriteLock extensionListLock = null;
    private ReadLock extensionListReadLock = null;
    private WriteLock extensionListWriteLock = null;
    private volatile List<IEventDispatcherExtension> extensionListCopy = null;
    
    private Map<String, Long> queueIsMissingLogIndex = null;
    private ReentrantLock queueIsMissingLogIndexLock = null;
    
    private ExecutorService executorService = null;
    
    private ConfigurationPropertyBindingRegistry configurationPropertyBindingRegistry = null;
    
    @Override
    public String getId()
    {
        return this.context == null ? null : this.id;
    }
    
    @Override
    public String getBundleId()
    {
        if (this.context == null)
        {
            return "";
        }
        return this.context.getBundleContext().getBundle().getSymbolicName();
    }
    
    @Override
    public String getBundleVersion()
    {
        if (this.context == null)
        {
            return "";
        }
        return this.context.getBundleContext().getBundle().getVersion().toString();
    }
    
    public EventDispatcherImpl()
    {
        super();
        this.queueIndex = new HashMap<String, QueueImpl>();
        this.queueIndexLock = new ReentrantReadWriteLock(true);
        this.queueIndexReadLock = this.queueIndexLock.readLock();
        this.queueIndexWriteLock = this.queueIndexLock.writeLock();
        
        this.osgiLifecycleLock = new ReentrantReadWriteLock(true);
        this.osgiLifecycleReadLock = this.osgiLifecycleLock.readLock();
        this.osgiLifecycleWriteLock = this.osgiLifecycleLock.writeLock();
        
        this.controllerList = new ArrayList<ControllerContainer>();
        this.controllerListScheduled = new ArrayList<ScheduledController>();
        this.controllerDetachIndex = new HashMap<IQueueController, ControllerContainer>();
        this.controllerListLock = new ReentrantReadWriteLock(true);
        this.controllerListReadLock = this.controllerListLock.readLock();
        this.controllerListWriteLock = this.controllerListLock.writeLock();
        
        this.extensionList = new ArrayList<IEventDispatcherExtension>();
        this.extensionListCopy = Collections.unmodifiableList(new ArrayList<IEventDispatcherExtension>());
        this.extensionListScheduled = new ArrayList<IEventDispatcherExtension>();
        this.extensionListLock = new ReentrantReadWriteLock(true);
        this.extensionListReadLock = this.extensionListLock.readLock();
        this.extensionListWriteLock = this.extensionListLock.writeLock();
        
        this.workerPool = new LinkedList<QueueWorker>();
        this.workerPoolLock = new ReentrantReadWriteLock(true);
        this.workerPoolReadLock = this.workerPoolLock.readLock();
        this.workerPoolWriteLock = this.workerPoolLock.writeLock();
        
        this.queueIsMissingLogIndex = new HashMap<String, Long>();
        this.queueIsMissingLogIndexLock = new ReentrantLock();
        
        this.serviceList = new ArrayList<ServiceContainer>();
        this.serviceDetachIndex = new HashMap<IQueueService, ServiceContainer>();
        this.serviceListScheduled = new ArrayList<ScheduledService>();
        this.serviceListLock = new ReentrantReadWriteLock(true);
        this.serviceListReadLock = this.serviceListLock.readLock();
        this.serviceListWriteLock = this.serviceListLock.writeLock();
        
        this.metrics = new MetricImpl(this, new PropertyBlockImpl(this), true);
        this.propertyBlock = createPropertyBlock();
        this.configurationPropertyBindingRegistry = new ConfigurationPropertyBindingRegistry();
        
    }
    
    @Override
    public void queueEvent(final String queueId, final Event event)
    {
        this.osgiLifecycleReadLock.lock();
        try
        {
            if (this.context == null)
            {
                return;
            }
            
            if (!this.activated)
            {
                return;
            }
            
            QueueImpl queue = null;
            this.queueIndexReadLock.lock();
            try
            {
                queue = this.queueIndex.get(queueId);
            }
            finally
            {
                this.queueIndexReadLock.unlock();
            }
            if (queue == null)
            {
                
                boolean log = false;
                this.queueIsMissingLogIndexLock.lock();
                try
                {
                    if ((this.queueIsMissingLogIndex.get(queueId) == null) || (this.queueIsMissingLogIndex.get(queueId).longValue() < (System.currentTimeMillis() - (1000L * 60L * 60L))))
                    {
                        log = true;
                        this.queueIsMissingLogIndex.put(queueId, System.currentTimeMillis());
                    }
                }
                finally
                {
                    this.queueIsMissingLogIndexLock.unlock();
                }
                if (log)
                {
                    log(LogService.LOG_ERROR, "Queue is missing " + queueId, null);
                }
                throw new QueueNotFoundException(queueId);
            }
            
            queue.queueEvent(event);
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
    }
    
    @Override
    public void queueEventList(final String queueId, final List<Event> eventList)
    {
        this.osgiLifecycleReadLock.lock();
        try
        {
            if (this.context == null)
            {
                return;
            }
            
            if (!this.activated)
            {
                return;
            }
            
            QueueImpl queue = null;
            this.queueIndexReadLock.lock();
            try
            {
                queue = this.queueIndex.get(queueId);
            }
            finally
            {
                this.queueIndexReadLock.unlock();
            }
            if (queue == null)
            {
                
                boolean log = false;
                this.queueIsMissingLogIndexLock.lock();
                try
                {
                    if ((this.queueIsMissingLogIndex.get(queueId) == null) || (this.queueIsMissingLogIndex.get(queueId).longValue() < (System.currentTimeMillis() - (1000L * 60L * 60L))))
                    {
                        log = true;
                        this.queueIsMissingLogIndex.put(queueId, System.currentTimeMillis());
                    }
                }
                finally
                {
                    this.queueIsMissingLogIndexLock.unlock();
                }
                if (log)
                {
                    log(LogService.LOG_ERROR, "Queue is missing " + queueId, null);
                }
                throw new QueueNotFoundException(queueId);
            }
            
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
    }
    
    @Override
    public List<String> getQueueIdList()
    {
        final List<String> queueIdList = new ArrayList<>();
        this.queueIndexReadLock.lock();
        try
        {
            for (final String id : this.queueIndex.keySet())
            {
                queueIdList.add(id);
            }
        }
        finally
        {
            this.queueIndexReadLock.unlock();
        }
        return Collections.unmodifiableList(queueIdList);
    }
    
    @Override
    public IQueue getQueue(final String queueId)
    {
        this.queueIndexReadLock.lock();
        try
        {
            return this.queueIndex.get(queueId);
        }
        finally
        {
            this.queueIndexReadLock.unlock();
        }
    }
    
    public void registerTimeOut(final QueueImpl queue, final TaskContainer taskContainer)
    {
        this.dispatcherGuardian.registerTimeOut(queue, taskContainer);
    }
    
    public void unregisterTimeOut(final QueueImpl queue, final TaskContainer taskContainer)
    {
        this.dispatcherGuardian.unregisterTimeOut(queue, taskContainer);
    }
    
    private ICounter counterQueueSize;
    private ICounter counterConfigurationSize;
    
    @Activate
    private void activate(final ComponentContext context, final Map<String, ?> properties) throws InvalidSyntaxException
    {
        if ((properties.get(EventDispatcherConstants.PROPERTY_ID) != null) && (!properties.get(EventDispatcherConstants.PROPERTY_ID).toString().isEmpty()))
        {
            this.id = properties.get(EventDispatcherConstants.PROPERTY_ID).toString();
        }
        else
        {
            this.id = "anonym-" + UUID.randomUUID();
        }
        
        final Collection<ServiceReference<IEventDispatcher>> dispatcherServiceRefences = context.getBundleContext().getServiceReferences(IEventDispatcher.class, "(" + EventDispatcherConstants.PROPERTY_ID + "=" + this.id + ")");
        if (!dispatcherServiceRefences.isEmpty())
        {
            for (final ServiceReference<IEventDispatcher> serviceReference : dispatcherServiceRefences)
            {
                if (context.getServiceReference() != serviceReference)
                {
                    throw new RuntimeException("SDC EventDispatcher with id '" + this.id + "' already exists");
                }
            }
        }
        
        this.osgiLifecycleWriteLock.lock();
        try
        {
            this.context = context;
            
            this.queueIndexReadLock.lock();
            try
            {
                this.counterQueueSize = this.metrics.counter(IMetrics.METRICS_QUEUE);
                if (!this.queueIndex.isEmpty())
                {
                    this.counterQueueSize.inc(this.queueIndex.size());
                }
            }
            finally
            {
                this.queueIndexReadLock.unlock();
            }
            
            this.counterConfigurationSize = this.metrics.counter(IMetrics.METRICS_EVENT_CONTROLLER);
            
            this.executorService = Executors.newCachedThreadPool();
            
            this.dispatcherGuardian = new DispatcherGuardian(this);
            this.dispatcherGuardian.start();
            
            this.spooledQueueWorkerScheduler = new SpooledQueueWorkerScheduler(this);
            this.spooledQueueWorkerScheduler.start();
            
            final Dictionary<String, Object> metricRegistryProperties = new Hashtable<>();
            metricRegistryProperties.put(Constants.SERVICE_DESCRIPTION, "Sodeac Metrics Registry for EventDispatcher");
            metricRegistryProperties.put(Constants.SERVICE_VENDOR, "Sodeac Framework");
            metricRegistryProperties.put("name", "sodeac-eventdispatcher-" + this.id);
            this.registrationList.add(context.getBundleContext().registerService(MetricRegistry.class.getName(), this.metricRegistry, metricRegistryProperties));
        }
        finally
        {
            this.osgiLifecycleWriteLock.unlock();
        }
        
        for (final IEventDispatcherExtension eventDispatcherExtension : this.extensionListScheduled)
        {
            try
            {
                this.bindEventDispatcherExtension(eventDispatcherExtension);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception bind scheduled extension", e);
            }
        }
        
        this.extensionListScheduled.clear();
        this.extensionListScheduled = null;
        
        for (final ScheduledService schedulesService : this.serviceListScheduled)
        {
            try
            {
                this.bindQueueService(schedulesService.queueService, schedulesService.serviceReference, schedulesService.properties);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception bind scheduled queue service", e);
            }
        }
        this.serviceListScheduled.clear();
        this.serviceListScheduled = null;
        
        for (final ScheduledController container : this.controllerListScheduled)
        {
            try
            {
                this.bindQueueController(container.queueController, container.serviceReference, container.properties);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "Exception bind scheduled queue controller", e);
            }
        }
        
        this.controllerListScheduled.clear();
        this.controllerListScheduled = null;
        
        this.activated = true;
        
    }
    
    @Deactivate
    private void deactivate(final ComponentContext context)
    {
        this.osgiLifecycleWriteLock.lock();
        
        try
        {
            for (final ServiceRegistration<?> reg : this.registrationList)
            {
                reg.unregister();
            }
            this.controllerListReadLock.lock();
            try
            {
                for (final ControllerContainer controllerContainer : this.controllerList)
                {
                    try
                    {
                        this.unregisterEventController(controllerContainer);
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "Exception on unregister event controller", e);
                    }
                    catch (final Error e)
                    {
                        log(LogService.LOG_ERROR, "Exception on unregister event controller", e);
                    }
                }
            }
            finally
            {
                this.controllerListReadLock.unlock();
            }
            
            this.queueIndexReadLock.lock();
            try
            {
                for (final Entry<String, QueueImpl> entry : this.queueIndex.entrySet())
                {
                    try
                    {
                        entry.getValue().dispose();
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "dispose queue on dispatcher shutdown", e);
                    }
                }
            }
            finally
            {
                this.queueIndexReadLock.unlock();
            }
            
            this.queueIndexWriteLock.lock();
            try
            {
                if (this.counterQueueSize != null)
                {
                    this.counterQueueSize.dec(this.queueIndex.size());
                    this.counterQueueSize = null;
                }
                this.queueIndex.clear();
            }
            finally
            {
                this.queueIndexWriteLock.unlock();
            }
            
            try
            {
                this.dispatcherGuardian.stopGuardian();
            }
            catch (final Exception e)
            {
            }
            
            try
            {
                this.spooledQueueWorkerScheduler.stopScheduler();
            }
            catch (final Exception e)
            {
            }
            
            this.counterQueueSize = null;
            this.counterConfigurationSize = null;
            
            for (final IEventDispatcherExtension eventDispatcherExtension : this.extensionListCopy)
            {
                try
                {
                    eventDispatcherExtension.unregisterEventDispatcher(this);
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "Exception on unregister dispatcher to extension", e);
                }
            }
            
            this.workerPoolWriteLock.lock();
            try
            {
                for (final QueueWorker worker : this.workerPool)
                {
                    try
                    {
                        worker.stopWorker();
                    }
                    catch (final Exception e)
                    {
                    }
                }
                this.workerPool.clear();
                this.workerPool = null;
            }
            finally
            {
                this.workerPoolWriteLock.unlock();
            }
            
            this.context = null;
            try
            {
                this.metrics.dispose();
            }
            catch (final Exception e)
            {
                e.printStackTrace();
            }
        }
        finally
        {
            this.osgiLifecycleWriteLock.unlock();
        }
        
        try
        {
            this.configurationPropertyBindingRegistry.clear();
        }
        catch (final Exception e)
        {
        }
    }
    
    @Reference(cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC)
    public void bindEventDispatcherExtension(final IEventDispatcherExtension eventDispatcherExtension)
    {
        this.osgiLifecycleReadLock.lock();
        try
        {
            if (this.context == null)
            {
                // wait for activate, before than collect in controllerListScheduled
                
                this.extensionListWriteLock.lock();
                try
                {
                    if (this.extensionListScheduled == null)
                    {
                        return;
                    }
                    
                    this.extensionListScheduled.add(eventDispatcherExtension);
                }
                finally
                {
                    this.extensionListWriteLock.unlock();
                }
                return;
            }
            
            this.extensionListWriteLock.lock();
            try
            {
                boolean alreadyConnected = false;
                for (final IEventDispatcherExtension extension : this.extensionList)
                {
                    if (extension == eventDispatcherExtension)
                    {
                        alreadyConnected = true;
                        break;
                    }
                }
                if (!alreadyConnected)
                {
                    this.extensionList.add(eventDispatcherExtension);
                    this.extensionListCopy = Collections.unmodifiableList(new ArrayList<IEventDispatcherExtension>(this.extensionList));
                }
                else
                {
                    return;
                }
            }
            finally
            {
                this.extensionListWriteLock.unlock();
            }
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
        
        this.registerDispatcherExtension(eventDispatcherExtension);
    }
    
    private void registerDispatcherExtension(final IEventDispatcherExtension eventDispatcherExtension)
    {
        try
        {
            eventDispatcherExtension.registerEventDispatcher(this);
            this.metrics.registerOnExtension(eventDispatcherExtension);
            
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "Exception on register dispatcher to extension", e);
        }
        
        this.controllerListReadLock.lock();
        try
        {
            for (final ControllerContainer controllerContainer : this.controllerList)
            {
                eventDispatcherExtension.registerEventController(this, controllerContainer.getQueueController(), controllerContainer.getProperties());
            }
        }
        finally
        {
            this.controllerListReadLock.unlock();
        }
        
        this.queueIndexReadLock.lock();
        try
        {
            for (final Entry<String, QueueImpl> entry : this.queueIndex.entrySet())
            {
                eventDispatcherExtension.registerEventQueue(this, entry.getValue());
                entry.getValue().registerOnExtension(eventDispatcherExtension);
            }
        }
        finally
        {
            this.queueIndexReadLock.unlock();
        }
    }
    
    public void unbindEventDispatcherExtension(final IEventDispatcherExtension eventDispatcherExtension)
    {
        this.osgiLifecycleReadLock.lock();
        try
        {
            this.extensionListWriteLock.lock();
            try
            {
                while (this.extensionList.remove(eventDispatcherExtension))
                { }
                this.extensionListCopy = Collections.unmodifiableList(new ArrayList<IEventDispatcherExtension>(this.extensionList));
            }
            finally
            {
                this.extensionListWriteLock.unlock();
            }
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
        
        try
        {
            eventDispatcherExtension.unregisterEventDispatcher(this);
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "Exception on unregister dispatcher to extension", e);
        }
    }
    
    @Reference(cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC)
    public void bindQueueController(final IQueueController queueController, final ServiceReference<IQueueController> serviceReference, final Map<String, ?> properties)
    {
        List<QueueComponentConfiguration> controllerConfigurationList = queueController.configureQueueController();
        this.osgiLifecycleReadLock.lock();
        try
        {
            if (this.context == null)
            {
                // wait for activate, before than collect in controllerListScheduled
                
                this.controllerListWriteLock.lock();
                try
                {
                    if (this.controllerListScheduled == null)
                    {
                        return;
                    }
                    
                    final ScheduledController controllerContainer = new ScheduledController();
                    controllerContainer.queueController = queueController;
                    controllerContainer.serviceReference = serviceReference;
                    controllerContainer.properties = properties;
                    
                    this.controllerListScheduled.add(controllerContainer);
                }
                finally
                {
                    this.controllerListWriteLock.unlock();
                }
                return;
            }
            
            if (controllerConfigurationList == null)
            {
                controllerConfigurationList = new ArrayList<QueueComponentConfiguration>();
                
                String eventDispatcherId = EventDispatcherConstants.DEFAULT_DISPATCHER_ID;
                if ((properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID) != null) &&
                    (properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID) instanceof String) &&
                    (!((String) properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID)).isEmpty()))
                {
                    eventDispatcherId = (String) properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID);
                }
                
                if ((!eventDispatcherId.equals(this.id)) && (!eventDispatcherId.equals(EventDispatcherConstants.ALL_DISPATCHERS)))
                {
                    return;
                }
                
                final List<String> queueIdList = getQueueIdsFromServiceProperties(properties);
                final List<String> queueConfigurationFilterList = getQueueConfigurationFilterListFromServiceProperties(properties);
                final Boolean dispableMetrics = getDisableMetricsFromServiceProperties(properties);
                final String name = properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME) instanceof String ? (String) properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME) : null;
                final String category = properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY) instanceof String ? (String) properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY) : null;
                if (queueIdList != null)
                {
                    for (final String queueId : queueIdList)
                    {
                        if ((queueId == null) || (queueId.isEmpty()))
                        {
                            continue;
                        }
                        final QueueComponentConfiguration.BoundedByQueueId boundedByQueueId = new QueueComponentConfiguration.BoundedByQueueId(queueId)
                            .setDispatcherId(eventDispatcherId)
                            .setName(name)
                            .setCategory(category)
                            .setAutoCreateQueue(true);
                        
                        if (dispableMetrics != null)
                        {
                            boundedByQueueId.setQueueMetricsRequirement(dispableMetrics.booleanValue() ? MetricsRequirement.PreferNoMetrics : MetricsRequirement.PreferMetrics);
                        }
                        
                        controllerConfigurationList.add(boundedByQueueId);
                    }
                }
                if (queueConfigurationFilterList != null)
                {
                    for (final String queueConfigurationFilter : queueConfigurationFilterList)
                    {
                        if ((queueConfigurationFilter == null) || (queueConfigurationFilter.isEmpty()))
                        {
                            continue;
                        }
                        final QueueComponentConfiguration.BoundedByQueueConfiguration boundedByQueueId = new QueueComponentConfiguration.BoundedByQueueConfiguration(queueConfigurationFilter)
                            .setDispatcherId(eventDispatcherId)
                            .setName(name)
                            .setCategory(category);
                        
                        if (dispableMetrics != null)
                        {
                            boundedByQueueId.setQueueMetricsRequirement(dispableMetrics.booleanValue() ? MetricsRequirement.PreferNoMetrics : MetricsRequirement.PreferMetrics);
                        }
                        
                        controllerConfigurationList.add(boundedByQueueId);
                    }
                }
                
                if (properties.get(EventDispatcherConstants.PROPERTY_CONSUME_EVENT_TOPIC) != null)
                {
                    if (properties.get(EventDispatcherConstants.PROPERTY_CONSUME_EVENT_TOPIC) instanceof final String topic)
                    {
                        if (!topic.isEmpty())
                        {
                            controllerConfigurationList.add(new QueueComponentConfiguration.SubscribeEvent(topic, null, EventType.PublishedByEventAdmin));
                        }
                    }
                    else
                    {
                        final List<String> topicList = new ArrayList<String>();
                        if (properties.get(EventDispatcherConstants.PROPERTY_CONSUME_EVENT_TOPIC) instanceof List)
                        {
                            for (final Object item : (List<?>) properties.get(EventDispatcherConstants.PROPERTY_CONSUME_EVENT_TOPIC))
                            {
                                if (item == null)
                                {
                                    continue;
                                }
                                if (!(item instanceof final String topic))
                                {
                                    continue;
                                }
                                if (topic.isEmpty())
                                {
                                    continue;
                                }
                                topicList.add(topic);
                            }
                        }
                        
                        if (properties.get(EventDispatcherConstants.PROPERTY_CONSUME_EVENT_TOPIC) instanceof String[])
                        {
                            for (final Object item : (String[]) properties.get(EventDispatcherConstants.PROPERTY_CONSUME_EVENT_TOPIC))
                            {
                                if (item == null)
                                {
                                    continue;
                                }
                                if (!(item instanceof final String topic))
                                {
                                    continue;
                                }
                                if (topic.isEmpty())
                                {
                                    continue;
                                }
                                topicList.add(topic);
                            }
                        }
                        
                        for (final String topic : topicList)
                        {
                            if (!topic.isEmpty())
                            {
                                controllerConfigurationList.add(new QueueComponentConfiguration.SubscribeEvent(topic, null, EventType.PublishedByEventAdmin));
                            }
                        }
                    }
                }
            }
            this.registerQueueControllerLifecycled(queueController, controllerConfigurationList, serviceReference.getBundle(), properties);
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
    }
    
    @Override
    public void registerQueueController(final IQueueController queueController, final Collection<QueueComponentConfiguration> controllerConfigurationList, final Bundle bundle, final Map<String, ?> properties)
    {
        if (controllerConfigurationList == null)
        {
            return;
        }
        
        if (this.context == null)
        {
            return;
        }
        
        this.osgiLifecycleReadLock.lock();
        try
        {
            registerQueueControllerLifecycled(queueController, controllerConfigurationList, bundle, properties);
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
        
    }
    
    private void registerQueueControllerLifecycled(final IQueueController queueController, final Collection<QueueComponentConfiguration> controllerConfigurationList, final Bundle bundle, final Map<String, ?> properties)
    {
        if (controllerConfigurationList == null)
        {
            return;
        }
        
        if (this.context == null)
        {
            return;
        }
        
        if (this.id == null)
        {
            return;
        }
        
        List<QueueComponentConfiguration.BoundedByQueueId> boundByIdList = null;
        List<QueueComponentConfiguration.BoundedByQueueConfiguration> boundedByQueueConfigurationList = null;
        List<QueueComponentConfiguration.SubscribeEvent> subscribeEventList = null;
        List<QueueComponentConfiguration.ChainDispatcherRuleConfiguration> chainDispatcherRuleConfigurationList = null;
        List<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration> runTaskOnQueuedInChainRuleConfigurationList = null;
        
        QueueComponentConfiguration.BoundedByQueueId boundedById;
        QueueComponentConfiguration.BoundedByQueueConfiguration boundedByQueueConfiguration;
        QueueComponentConfiguration.SubscribeEvent subscribeEvent;
        for (final QueueComponentConfiguration config : controllerConfigurationList)
        {
            if (config instanceof QueueComponentConfiguration.BoundedByQueueId)
            {
                boundedById = (QueueComponentConfiguration.BoundedByQueueId) config;
                if ((boundedById.getDispatcherId() != null) && (!boundedById.getDispatcherId().equals(this.id)))
                {
                    continue;
                }
                if (boundByIdList == null)
                {
                    boundByIdList = new ArrayList<QueueComponentConfiguration.BoundedByQueueId>();
                }
                boundByIdList.add(boundedById.copy());
            }
            if (config instanceof QueueComponentConfiguration.BoundedByQueueConfiguration)
            {
                boundedByQueueConfiguration = (QueueComponentConfiguration.BoundedByQueueConfiguration) config;
                if ((boundedByQueueConfiguration.getDispatcherId() != null) && (!boundedByQueueConfiguration.getDispatcherId().equals(this.id)) && (!boundedByQueueConfiguration.getDispatcherId()
                                                                                                                                                                                .equals(EventDispatcherConstants.ALL_DISPATCHERS)))
                {
                    continue;
                }
                if (boundedByQueueConfigurationList == null)
                {
                    boundedByQueueConfigurationList = new ArrayList<QueueComponentConfiguration.BoundedByQueueConfiguration>();
                }
                boundedByQueueConfigurationList.add(boundedByQueueConfiguration.copy());
            }
            if (config instanceof QueueComponentConfiguration.SubscribeEvent)
            {
                subscribeEvent = (QueueComponentConfiguration.SubscribeEvent) config;
                if (subscribeEventList == null)
                {
                    subscribeEventList = new ArrayList<QueueComponentConfiguration.SubscribeEvent>();
                }
                subscribeEventList.add(subscribeEvent.copy());
            }
            if (config instanceof QueueComponentConfiguration.ChainDispatcherRuleConfiguration)
            {
                if (chainDispatcherRuleConfigurationList == null)
                {
                    chainDispatcherRuleConfigurationList = new ArrayList<QueueComponentConfiguration.ChainDispatcherRuleConfiguration>();
                }
                chainDispatcherRuleConfigurationList.add(((QueueComponentConfiguration.ChainDispatcherRuleConfiguration) config).copy());
            }
            if (config instanceof QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration)
            {
                if (runTaskOnQueuedInChainRuleConfigurationList == null)
                {
                    runTaskOnQueuedInChainRuleConfigurationList = new ArrayList<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration>();
                }
                runTaskOnQueuedInChainRuleConfigurationList.add(((QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration) config).copy());
            }
        }
        
        if (((boundByIdList == null) || boundByIdList.isEmpty()) &&
            ((boundedByQueueConfigurationList == null) || boundedByQueueConfigurationList.isEmpty()))
        {
            return;
        }
        
        ControllerContainer controllerContainer = null;
        
        this.controllerListWriteLock.lock();
        try
        {
            controllerContainer = this.controllerDetachIndex.get(queueController);
            
            if (controllerContainer == null)
            {
                controllerContainer = new ControllerContainer(
                    this, queueController, properties,
                    boundByIdList,
                    boundedByQueueConfigurationList,
                    subscribeEventList,
                    chainDispatcherRuleConfigurationList,
                    runTaskOnQueuedInChainRuleConfigurationList
                );
                
                this.controllerDetachIndex.put(queueController, controllerContainer);
                this.controllerList.add(controllerContainer);
                
                if (this.counterConfigurationSize != null)
                {
                    this.counterConfigurationSize.inc();
                }
                
                this.configurationPropertyBindingRegistry.register(controllerContainer);
            }
            registerQueueController(controllerContainer);
        }
        finally
        {
            this.controllerListWriteLock.unlock();
        }
    }
    
    private boolean registerQueueController(final ControllerContainer controllerContainer)
    {
        if (this.context == null)
        {
            return false;
        }
        
        if (this.id == null)
        {
            return false;
        }
        
        this.extensionListReadLock.lock();
        try
        {
            if (controllerContainer.isRegistered())
            {
                return false;
            }
            
            controllerContainer.setRegistered(true);
            
            if (((controllerContainer.getBoundByIdList() == null) ||
                 controllerContainer.getBoundByIdList().isEmpty()) &&
                ((controllerContainer.getBoundedByQueueConfigurationList() == null) ||
                 controllerContainer.getBoundedByQueueConfigurationList().isEmpty()))
            {
                log(LogService.LOG_WARNING, "Missing QueueId or ConfigurationFilter", null);
                return false;
            }
            
            try
            {
                getMetrics().meter(IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_CREATE).mark();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "mark metric register controller", e);
            }
            
            ITimer.Context timerContext = null;
            try
            {
                timerContext = getMetrics().timer(IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_CREATE).time();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "metric timer register controller", e);
            }
            
            QueueImpl queue = null;
            
            boolean controllerInUse = false;
            final QueueBindingModifyFlags modifyFlags = new QueueBindingModifyFlags();
            
            if (controllerContainer.getBoundByIdList() != null)
            {
                for (final BoundedByQueueId boundedQueueId : controllerContainer.getBoundByIdList())
                {
                    if (boundedQueueId.getQueueId() == null)
                    {
                        continue;
                    }
                    if (boundedQueueId.getQueueId().isEmpty())
                    {
                        continue;
                    }
                    if ((boundedQueueId.getDispatcherId() != null) && (!boundedQueueId.getDispatcherId().equals(this.id)) && (!boundedQueueId.getDispatcherId().equals(EventDispatcherConstants.ALL_DISPATCHERS)))
                    {
                        continue;
                    }
                    
                    this.queueIndexReadLock.lock();
                    try
                    {
                        queue = this.queueIndex.get(boundedQueueId.getQueueId());
                    }
                    finally
                    {
                        this.queueIndexReadLock.unlock();
                    }
                    if (queue != null)
                    {
                        queue.setController(controllerContainer);
                    }
                    else if ((queue == null) && boundedQueueId.isAutoCreateQueue()) // autocreate
                    {
                        this.queueIndexWriteLock.lock();
                        try
                        {
                            queue = this.queueIndex.get(boundedQueueId.getQueueId());
                            
                            if (queue == null)
                            {
                                try
                                {
                                    getMetrics().meter(IMetrics.METRICS_QUEUE, IMetrics.METRICS_CREATE).mark();
                                }
                                catch (final Exception e)
                                {
                                    log(LogService.LOG_ERROR, "mark metric queue create", e);
                                }
                                
                                ITimer.Context createQueueTimerContext = null;
                                try
                                {
                                    createQueueTimerContext = getMetrics().timer(IMetrics.METRICS_QUEUE, IMetrics.METRICS_CREATE).time();
                                }
                                catch (final Exception e)
                                {
                                    log(LogService.LOG_ERROR, "metric timer queue create", e);
                                }
                                
                                final String name = (boundedQueueId.getName() == null || boundedQueueId.getName().isEmpty()) ? controllerContainer.getQueueController().getClass().getSimpleName() : boundedQueueId.getName();
                                final String category = (boundedQueueId.getCategory() == null || boundedQueueId.getCategory().isEmpty()) ? null : boundedQueueId.getCategory();
                                
                                queue = new QueueImpl(boundedQueueId.getQueueId(), this, !controllerContainer.isDisableQueueMetrics(), name, category, null, null);
                                this.queueIndex.put(boundedQueueId.getQueueId(), queue);
                                
                                if (this.counterQueueSize != null)
                                {
                                    this.counterQueueSize.inc();
                                }
                                
                                for (final IEventDispatcherExtension extension : this.extensionListCopy)
                                {
                                    try
                                    {
                                        extension.registerEventQueue(this, queue);
                                        queue.registerOnExtension(extension);
                                    }
                                    catch (final Exception e)
                                    {
                                        log(LogService.LOG_ERROR, "register new queue to extension", e);
                                    }
                                }
                                
                                this.serviceListReadLock.lock();
                                try
                                {
                                    for (final ServiceContainer serviceContainer : this.serviceList)
                                    {
                                        modifyFlags.reset();
                                        
                                        queue.checkForService(serviceContainer, modifyFlags);
                                    }
                                    
                                    try
                                    {
                                        getMetrics().histogram(IMetrics.METRICS_QUEUE, IMetrics.METRICS_CREATE, IMetrics.METRICS_SERVICE, IMetrics.METRICS_MATCH_CHECK).update(this.serviceList.size());
                                    }
                                    catch (final Exception e)
                                    {
                                        log(LogService.LOG_ERROR, "metric histogram queue create", e);
                                    }
                                }
                                finally
                                {
                                    this.serviceListReadLock.unlock();
                                }
                                
                                if (createQueueTimerContext != null)
                                {
                                    try
                                    {
                                        createQueueTimerContext.stop();
                                    }
                                    catch (final Exception e)
                                    {
                                    }
                                }
                            }
                        }
                        finally
                        {
                            this.queueIndexWriteLock.unlock();
                        }
                        
                        controllerInUse = true;
                        queue.setController(controllerContainer);
                    } // end autocreate
                }
            }
            
            if (controllerContainer.getBoundedByQueueConfigurationList() != null)
            {
                for (final BoundedByQueueConfiguration boundedByQueueConfiguration : controllerContainer.getBoundedByQueueConfigurationList())
                {
                    if (boundedByQueueConfiguration.getLdapFilter() == null)
                    {
                        continue;
                    }
                    if (boundedByQueueConfiguration.getLdapFilter().isEmpty())
                    {
                        continue;
                    }
                    
                    try
                    {
                        this.queueIndexReadLock.lock();
                        try
                        {
                            for (final Entry<String, QueueImpl> entry : this.queueIndex.entrySet())
                            {
                                modifyFlags.reset();
                                entry.getValue().checkForController(controllerContainer, modifyFlags);
                                if (modifyFlags.isGlobalSet() || modifyFlags.isScopeSet())
                                {
                                    controllerInUse = true;
                                }
                            }
                            
                            try
                            {
                                getMetrics().histogram(IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_CREATE, IMetrics.METRICS_QUEUE, IMetrics.METRICS_MATCH_CHECK).update(this.queueIndex.size());
                            }
                            catch (final Exception e)
                            {
                                log(LogService.LOG_ERROR, "metric histogram register controller", e);
                            }
                        }
                        finally
                        {
                            this.queueIndexReadLock.unlock();
                        }
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "check queue binding for controller by configuration filter", e);
                    }
                }
            }
            
            if (timerContext != null)
            {
                try
                {
                    timerContext.stop();
                }
                catch (final Exception e)
                {
                }
            }
            
            return controllerInUse;
        }
        finally
        {
            this.extensionListReadLock.unlock();
        }
    }
    
    @Override
    public void unregisterQueueController(final IQueueController queueController)
    {
        this.unbindQueueController(queueController);
    }
    
    public void unbindQueueController(final IQueueController queueController)
    {
        ControllerContainer controllerContainer = null;
        this.osgiLifecycleReadLock.lock();
        try
        {
            
            this.controllerListWriteLock.lock();
            try
            {
                controllerContainer = this.controllerDetachIndex.get(queueController);
                
                if (controllerContainer == null)
                {
                    return;
                }
                
                while (this.controllerList.remove(controllerContainer))
                {
                    if (this.counterConfigurationSize != null)
                    {
                        this.counterConfigurationSize.dec();
                    }
                }
                this.controllerDetachIndex.remove(queueController);
                this.configurationPropertyBindingRegistry.unregister(controllerContainer);
            }
            finally
            {
                this.controllerListWriteLock.unlock();
            }
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
        
        this.unregisterEventController(controllerContainer);
        
        for (final IEventDispatcherExtension extension : this.extensionListCopy)
        {
            try
            {
                extension.unregisterEventController(this, queueController);
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "unregister eventcontroller from extension", e);
            }
        }
    }
    
    private boolean unregisterEventController(final ControllerContainer controllerContainer)
    {
        boolean registered = false;
        List<QueueImpl> registeredOnQueueList = null;
        List<QueueImpl> queueRemoveList = null;
        
        try
        {
            getMetrics().meter(IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_DISPOSE).mark();
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "mark metric register controller", e);
        }
        
        ITimer.Context timerContext = null;
        try
        {
            timerContext = getMetrics().timer(IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_DISPOSE).time();
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "metric timer register controller", e);
        }
        
        this.queueIndexReadLock.lock();
        try
        {
            for (final Entry<String, QueueImpl> entry : this.queueIndex.entrySet())
            {
                if (entry.getValue().unsetController(controllerContainer, true))
                {
                    if (registeredOnQueueList == null)
                    {
                        registeredOnQueueList = new ArrayList<QueueImpl>();
                    }
                    registered = true;
                    registeredOnQueueList.add(entry.getValue());
                }
                
                if (entry.getValue().getControllerSize() == 0)
                {
                    if (queueRemoveList == null)
                    {
                        queueRemoveList = new ArrayList<QueueImpl>();
                    }
                    queueRemoveList.add(entry.getValue());
                }
            }
            try
            {
                getMetrics().histogram(IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_DISPOSE, IMetrics.METRICS_QUEUE, IMetrics.METRICS_MATCH_CHECK).update(this.queueIndex.size());
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "metric histogram unregister controller", e);
            }
        }
        finally
        {
            this.queueIndexReadLock.unlock();
        }
        
        if (queueRemoveList != null)
        {
            this.queueIndexWriteLock.lock();
            try
            {
                for (final QueueImpl queue : queueRemoveList)
                {
                    
                    try
                    {
                        getMetrics().meter(IMetrics.METRICS_QUEUE, IMetrics.METRICS_DISPOSE).mark();
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "mark metric queue disponse", e);
                    }
                    
                    ITimer.Context removeQueueTimerContext = null;
                    try
                    {
                        removeQueueTimerContext = getMetrics().timer(IMetrics.METRICS_QUEUE, IMetrics.METRICS_DISPOSE).time();
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "metric timer queue dispose", e);
                    }
                    
                    try
                    {
                        queue.dispose();
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "dispose queue after remove all controller", e);
                    }
                    
                    this.queueIndex.remove(queue.getId());
                    this.counterQueueSize.dec();
                    
                    if (removeQueueTimerContext != null)
                    {
                        try
                        {
                            removeQueueTimerContext.stop();
                        }
                        catch (final Exception e)
                        {
                        }
                    }
                    
                }
            }
            finally
            {
                this.queueIndexWriteLock.unlock();
            }
        }
        
        if (timerContext != null)
        {
            try
            {
                timerContext.stop();
            }
            catch (final Exception e)
            {
            }
        }
        
        return registered;
    }
    
    private void checkControllerForQueue(final QueueImpl queue)
    {
        if (queue.getControllerSize() > 0)
        {
            return;
        }
        
        if (queue instanceof IQueueChildScope)
        {
            return;
        }
        
        this.queueIndexWriteLock.lock();
        try
        {
            try
            {
                getMetrics().meter(IMetrics.METRICS_QUEUE, IMetrics.METRICS_DISPOSE).mark();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "mark metric queue disponse", e);
            }
            
            ITimer.Context removeQueueTimerContext = null;
            try
            {
                removeQueueTimerContext = getMetrics().timer(IMetrics.METRICS_QUEUE, IMetrics.METRICS_DISPOSE).time();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "metric timer queue dispose", e);
            }
            
            try
            {
                queue.dispose();
            }
            catch (final Exception e)
            {
                log(LogService.LOG_ERROR, "dispose queue after removed all controller", e);
            }
            
            this.queueIndex.remove(queue.getId());
            this.counterQueueSize.dec();
            
            if (removeQueueTimerContext != null)
            {
                try
                {
                    removeQueueTimerContext.stop();
                }
                catch (final Exception e)
                {
                }
            }
        }
        finally
        {
            this.queueIndexWriteLock.unlock();
        }
    }
    
    @Reference(cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC)
    public void bindQueueService(final IQueueService queueService, final ServiceReference<IQueueController> serviceReference, final Map<String, ?> properties)
    {
        List<QueueComponentConfiguration> serviceConfigurationList = queueService.configureQueueService();
        this.osgiLifecycleReadLock.lock();
        try
        {
            if (this.context == null)
            {
                // wait for activate, => collect in serviceListScheduled
                
                this.serviceListWriteLock.lock();
                try
                {
                    if (this.serviceListScheduled == null)
                    {
                        return;
                    }
                    
                    final ScheduledService scheduledService = new ScheduledService();
                    scheduledService.queueService = queueService;
                    scheduledService.properties = properties;
                    scheduledService.serviceReference = serviceReference;
                    
                    this.serviceListScheduled.add(scheduledService);
                }
                finally
                {
                    this.serviceListWriteLock.unlock();
                }
                return;
            }
            
            if (serviceConfigurationList == null)
            {
                serviceConfigurationList = new ArrayList<QueueComponentConfiguration>();
                
                String eventDispatcherId = EventDispatcherConstants.DEFAULT_DISPATCHER_ID;
                if ((properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID) != null) &&
                    (properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID) instanceof String) &&
                    (!((String) properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID)).isEmpty()))
                {
                    eventDispatcherId = (String) properties.get(EventDispatcherConstants.PROPERTY_DISPATCHER_ID);
                }
                
                if ((!eventDispatcherId.equals(this.id)) && (!eventDispatcherId.equals(EventDispatcherConstants.ALL_DISPATCHERS)))
                {
                    return;
                }
                
                final List<String> queueIdList = getQueueIdsFromServiceProperties(properties);
                final List<String> queueConfigurationFilterList = getQueueConfigurationFilterListFromServiceProperties(properties);
                final Boolean dispableMetrics = getDisableMetricsFromServiceProperties(properties);
                final String name = properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME) instanceof String ? (String) properties.get(EventDispatcherConstants.PROPERTY_JMX_NAME) : null;
                final String category = properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY) instanceof String ? (String) properties.get(EventDispatcherConstants.PROPERTY_JMX_CATEGORY) : null;
                if (queueIdList != null)
                {
                    for (final String queueId : queueIdList)
                    {
                        if ((queueId == null) || (queueId.isEmpty()))
                        {
                            continue;
                        }
                        final QueueComponentConfiguration.BoundedByQueueId boundedByQueueId = new QueueComponentConfiguration.BoundedByQueueId(queueId)
                            .setDispatcherId(eventDispatcherId)
                            .setName(name)
                            .setCategory(category)
                            .setAutoCreateQueue(true);
                        
                        if (dispableMetrics != null)
                        {
                            boundedByQueueId.setQueueMetricsRequirement(dispableMetrics.booleanValue() ? MetricsRequirement.PreferNoMetrics : MetricsRequirement.PreferMetrics);
                        }
                        
                        serviceConfigurationList.add(boundedByQueueId);
                    }
                }
                if (queueConfigurationFilterList != null)
                {
                    for (final String queueConfigurationFilter : queueConfigurationFilterList)
                    {
                        if ((queueConfigurationFilter == null) || (queueConfigurationFilter.isEmpty()))
                        {
                            continue;
                        }
                        final QueueComponentConfiguration.BoundedByQueueConfiguration boundedByQueueId = new QueueComponentConfiguration.BoundedByQueueConfiguration(queueConfigurationFilter)
                            .setDispatcherId(eventDispatcherId)
                            .setName(name)
                            .setCategory(category);
                        
                        if (dispableMetrics != null)
                        {
                            boundedByQueueId.setQueueMetricsRequirement(dispableMetrics.booleanValue() ? MetricsRequirement.PreferNoMetrics : MetricsRequirement.PreferMetrics);
                        }
                        
                        serviceConfigurationList.add(boundedByQueueId);
                    }
                }
                
                String serviceId = null;
                long startDelayMS = 0L;
                long timeOutMS = -1L;
                long hbTimeOutMS = -1L;
                long periodicRepetitionInterval = -1L;
                
                try
                {
                    serviceId = (String) properties.get(EventDispatcherConstants.PROPERTY_SERVICE_ID);
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "problems with serviceid", e);
                }
                
                try
                {
                    startDelayMS = getMillis(properties.get(EventDispatcherConstants.PROPERTY_START_DELAY_MS), startDelayMS);
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "problems with startdelayvalue", e);
                }
                
                try
                {
                    timeOutMS = getMillis(properties.get(EventDispatcherConstants.PROPERTY_TIMEOUT_MS), timeOutMS);
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "problems with timeoutvalue", e);
                }
                
                try
                {
                    hbTimeOutMS = getMillis(properties.get(EventDispatcherConstants.PROPERTY_HB_TIMEOUT_MS), hbTimeOutMS);
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "problems with heartbeattimeoutvalue", e);
                }
                
                try
                {
                    periodicRepetitionInterval = getMillis(properties.get(EventDispatcherConstants.PROPERTY_PERIODIC_REPETITION_INTERVAL), periodicRepetitionInterval);
                }
                catch (final Exception e)
                {
                    log(LogService.LOG_ERROR, "problems with periodic repetition interval", e);
                }
                
                if ((serviceId == null) || serviceId.isEmpty())
                {
                    serviceId = "SERVICE_" + UUID.randomUUID();
                }
                
                serviceConfigurationList.add(
                    new QueueComponentConfiguration.QueueServiceConfiguration(serviceId)
                        .setName(name)
                        .setCategory(category)
                        .setStartDelayInMS(startDelayMS)
                        .setTimeOutInMS(timeOutMS)
                        .setHeartbeatTimeOutInMS(hbTimeOutMS)
                        .setPeriodicRepetitionIntervalMS(periodicRepetitionInterval));
            }
            registerQueueServiceLifecycled(queueService, serviceConfigurationList, serviceReference.getBundle(), properties);
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
    }
    
    @Override
    public void registerQueueService(final IQueueService queueService, final Collection<QueueComponentConfiguration> serviceConfigurationList, final Bundle bundle, final Map<String, ?> properties)
    {
        if (serviceConfigurationList == null)
        {
            return;
        }
        
        if (this.context == null)
        {
            return;
        }
        
        this.osgiLifecycleReadLock.lock();
        try
        {
            registerQueueServiceLifecycled(queueService, serviceConfigurationList, bundle, properties);
        }
        finally
        {
            this.extensionListReadLock.unlock();
        }
    }
    
    public void registerQueueServiceLifecycled(final IQueueService queueService, final Collection<QueueComponentConfiguration> serviceConfigurationList, final Bundle bundle, final Map<String, ?> properties)
    {
        if (serviceConfigurationList == null)
        {
            return;
        }
        
        if (this.context == null)
        {
            return;
        }
        if (this.id == null)
        {
            return;
        }
        List<QueueComponentConfiguration.BoundedByQueueId> boundByIdList = null;
        List<QueueComponentConfiguration.BoundedByQueueConfiguration> boundedByQueueConfigurationList = null;
        List<QueueComponentConfiguration.QueueServiceConfiguration> serviceBehaviorConfigurationList = null;
        List<QueueComponentConfiguration.ChainDispatcherRuleConfiguration> chainDispatcherRuleConfigurationList = null;
        List<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration> runTaskOnQueuedInChainRuleConfigurationList = null;
        
        QueueComponentConfiguration.BoundedByQueueId boundedById;
        QueueComponentConfiguration.BoundedByQueueConfiguration boundedByQueueConfiguration;
        QueueComponentConfiguration.QueueServiceConfiguration serviceConfiguration;
        for (final QueueComponentConfiguration config : serviceConfigurationList)
        {
            if (config instanceof QueueComponentConfiguration.BoundedByQueueId)
            {
                boundedById = (QueueComponentConfiguration.BoundedByQueueId) config;
                if ((boundedById.getDispatcherId() != null) && (!boundedById.getDispatcherId().equals(this.id)) && (!boundedById.getDispatcherId().equals(EventDispatcherConstants.ALL_DISPATCHERS)))
                {
                    continue;
                }
                if (boundByIdList == null)
                {
                    boundByIdList = new ArrayList<QueueComponentConfiguration.BoundedByQueueId>();
                }
                boundByIdList.add(boundedById.copy());
            }
            if (config instanceof QueueComponentConfiguration.BoundedByQueueConfiguration)
            {
                boundedByQueueConfiguration = (QueueComponentConfiguration.BoundedByQueueConfiguration) config;
                if ((boundedByQueueConfiguration.getDispatcherId() != null) && (!boundedByQueueConfiguration.getDispatcherId().equals(this.id)) && (!boundedByQueueConfiguration.getDispatcherId()
                                                                                                                                                                                .equals(EventDispatcherConstants.ALL_DISPATCHERS)))
                {
                    continue;
                }
                if (boundedByQueueConfigurationList == null)
                {
                    boundedByQueueConfigurationList = new ArrayList<QueueComponentConfiguration.BoundedByQueueConfiguration>();
                }
                boundedByQueueConfigurationList.add(boundedByQueueConfiguration.copy());
            }
            if (config instanceof QueueComponentConfiguration.QueueServiceConfiguration)
            {
                serviceConfiguration = (QueueComponentConfiguration.QueueServiceConfiguration) config;
                if (serviceBehaviorConfigurationList == null)
                {
                    serviceBehaviorConfigurationList = new ArrayList<QueueComponentConfiguration.QueueServiceConfiguration>();
                }
                serviceBehaviorConfigurationList.add(serviceConfiguration.copy());
            }
            if (config instanceof QueueComponentConfiguration.ChainDispatcherRuleConfiguration)
            {
                if (chainDispatcherRuleConfigurationList == null)
                {
                    chainDispatcherRuleConfigurationList = new ArrayList<QueueComponentConfiguration.ChainDispatcherRuleConfiguration>();
                }
                chainDispatcherRuleConfigurationList.add(((QueueComponentConfiguration.ChainDispatcherRuleConfiguration) config).copy());
            }
            if (config instanceof QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration)
            {
                if (runTaskOnQueuedInChainRuleConfigurationList == null)
                {
                    runTaskOnQueuedInChainRuleConfigurationList = new ArrayList<QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration>();
                }
                runTaskOnQueuedInChainRuleConfigurationList.add(((QueueComponentConfiguration.RunTaskOnTriggerRuleConfiguration) config).copy());
            }
        }
        
        if (((boundByIdList == null) || boundByIdList.isEmpty()) &&
            ((boundedByQueueConfigurationList == null) || boundedByQueueConfigurationList.isEmpty()))
        {
            return;
        }
        
        ServiceContainer serviceContainer = null;
        this.serviceListWriteLock.lock();
        try
        {
            serviceContainer = this.serviceDetachIndex.get(queueService);
            
            if (serviceContainer == null)
            {
                serviceContainer = new ServiceContainer(
                    this,
                    boundByIdList,
                    boundedByQueueConfigurationList,
                    serviceBehaviorConfigurationList,
                    chainDispatcherRuleConfigurationList,
                    runTaskOnQueuedInChainRuleConfigurationList
                );
                serviceContainer.setQueueService(queueService);
                serviceContainer.setProperties(properties);
                
                this.serviceList.add(serviceContainer);
                this.serviceDetachIndex.put(queueService, serviceContainer);
                this.configurationPropertyBindingRegistry.register(serviceContainer);
            }
            registerQueueService(serviceContainer);
        }
        finally
        {
            this.serviceListWriteLock.unlock();
        }
    }
    
    private boolean registerQueueService(final ServiceContainer serviceContainer)
    {
        this.extensionListReadLock.lock();
        try
        {
            if (serviceContainer.isRegistered())
            {
                return false;
            }
            
            serviceContainer.setRegistered(true);
            
            if (((serviceContainer.getBoundByIdList() == null) ||
                 serviceContainer.getBoundByIdList().isEmpty()) &&
                ((serviceContainer.getBoundedByQueueConfigurationList() == null) ||
                 serviceContainer.getBoundedByQueueConfigurationList().isEmpty()))
            {
                log(LogService.LOG_WARNING, "Missing queueId or queueConfigurationFilter for service", null);
                return false;
            }
            
            final QueueBindingModifyFlags modifyFlags = new QueueBindingModifyFlags();
            
            if (serviceContainer.getBoundByIdList() != null)
            {
                for (final QueueComponentConfiguration.BoundedByQueueId boundedByQueueId : serviceContainer.getBoundByIdList())
                {
                    if (boundedByQueueId.getQueueId() == null)
                    {
                        continue;
                    }
                    if (boundedByQueueId.getQueueId().isEmpty())
                    {
                        continue;
                    }
                    this.queueIndexReadLock.lock();
                    QueueImpl queue = null;
                    try
                    {
                        queue = this.queueIndex.get(boundedByQueueId.getQueueId());
                        
                    }
                    finally
                    {
                        this.queueIndexReadLock.unlock();
                    }
                    
                    if (queue != null)
                    {
                        modifyFlags.reset();
                        queue.checkForService(serviceContainer, modifyFlags);
                    }
                }
            }
            if (serviceContainer.getBoundedByQueueConfigurationList() != null)
            {
                this.queueIndexReadLock.lock();
                try
                {
                    for (final Entry<String, QueueImpl> entry : this.queueIndex.entrySet())
                    {
                        modifyFlags.reset();
                        entry.getValue().checkForService(serviceContainer, modifyFlags);
                    }
                }
                finally
                {
                    this.queueIndexReadLock.unlock();
                }
            }
            
            return true;
        }
        finally
        {
            this.extensionListReadLock.unlock();
        }
    }
    
    @Override
    public void unregisterQueueService(final IQueueService queueService)
    {
        this.unbindQueueService(queueService);
    }
    
    public void unbindQueueService(final IQueueService queueService)
    {
        ServiceContainer serviceContainer = null;
        this.osgiLifecycleReadLock.lock();
        try
        {
            this.serviceListWriteLock.lock();
            try
            {
                serviceContainer = this.serviceDetachIndex.get(queueService);
                if (serviceContainer == null)
                {
                    return;
                }
                
                this.serviceDetachIndex.remove(queueService);
                while (this.serviceList.remove(serviceContainer))
                { }
                
                this.configurationPropertyBindingRegistry.unregister(serviceContainer);
            }
            finally
            {
                this.serviceListWriteLock.unlock();
            }
        }
        finally
        {
            this.osgiLifecycleReadLock.unlock();
        }
        this.unregisterQueueService(serviceContainer);
        
    }
    
    private boolean unregisterQueueService(final ServiceContainer serviceContainer)
    {
        final boolean registered = false;
        this.queueIndexReadLock.lock();
        try
        {
            for (final Entry<String, QueueImpl> entry : this.queueIndex.entrySet())
            {
                entry.getValue().unsetService(serviceContainer, true);
            }
        }
        finally
        {
            this.queueIndexReadLock.unlock();
        }
        
        return registered;
    }
    
    protected void log(final int logServiceLevel, final String logMessage, final Throwable e)
    {
        
        try
        {
            final LogService logService = this.logService;
            final ComponentContext context = this.context;
            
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
    
    public ComponentContext getContext()
    {
        return this.context;
    }
    
    public LogService getLogService()
    {
        return this.logService;
    }
    
    public MetricRegistry getMetricRegistry()
    {
        return this.metricRegistry;
    }
    
    public IMetrics getMetrics()
    {
        return this.metrics;
    }
    
    @Override
    public PropertyBlockImpl createPropertyBlock()
    {
        return new PropertyBlockImpl(this);
    }
    
    public List<IEventDispatcherExtension> getEventDispatcherExtensionList()
    {
        return this.extensionListCopy;
    }
    
    protected boolean addToWorkerPool(final QueueWorker worker)
    {
        if (!worker.isGo())
        {
            return false;
        }
        if (worker.getEventQueue() != null)
        {
            return false;
        }
        worker.setSpoolTimeStamp(System.currentTimeMillis());
        this.workerPoolWriteLock.lock();
        try
        {
            this.workerPool.addFirst(worker);
        }
        finally
        {
            this.workerPoolWriteLock.unlock();
        }
        
        return true;
    }
    
    protected QueueWorker getFromWorkerPool()
    {
        this.workerPoolWriteLock.lock();
        try
        {
            QueueWorker foundWorker = null;
            while (!this.workerPool.isEmpty())
            {
                foundWorker = this.workerPool.removeFirst();
                if (!foundWorker.isGo())
                {
                    continue;
                }
                if (foundWorker.getEventQueue() != null)
                {
                    continue;
                }
                if (!foundWorker.isAlive())
                {
                    continue;
                }
                return foundWorker;
            }
            return null;
        }
        finally
        {
            this.workerPoolWriteLock.unlock();
        }
    }
    
    protected void checkTimeoutWorker()
    {
        this.workerPoolWriteLock.lock();
        try
        {
            final long shutdownTimeStamp = System.currentTimeMillis() - QueueWorker.DEFAULT_SHUTDOWN_TIME;
            final LinkedList<QueueWorker> removeList = new LinkedList<QueueWorker>();
            for (final QueueWorker worker : this.workerPool)
            {
                try
                {
                    if (worker.getEventQueue() != null)
                    {
                        removeList.add(worker);
                        continue;
                    }
                    if (!worker.isGo())
                    {
                        removeList.add(worker);
                        continue;
                    }
                    if (worker.getSpoolTimeStamp() < shutdownTimeStamp)
                    {
                        removeList.add(worker);
                        continue;
                    }
                }
                catch (final Exception e)
                {
                }
                catch (final Error e)
                {
                }
            }
            for (final QueueWorker remove : removeList)
            {
                try
                {
                    this.workerPool.remove(remove);
                    remove.stopWorker();
                }
                catch (final Exception e)
                {
                    this.log(LogService.LOG_ERROR, "remove spooled worker", e);
                }
                catch (final Error e)
                {
                    this.log(LogService.LOG_ERROR, "remove spooled worker", e);
                }
            }
            removeList.clear();
        }
        finally
        {
            this.workerPoolWriteLock.unlock();
        }
    }
    
    protected SpooledQueueWorker scheduleQueueWorker(final QueueImpl queue, final long wakeUpTime)
    {
        return this.spooledQueueWorkerScheduler.scheduleQueueWorker(queue, wakeUpTime);
    }
    
    public void executeOnTaskTimeOut(final IOnTaskTimeout controller, final IQueue queue, final IQueueTask task)
    {
        try
        {
            this.executorService.submit(new Callable<IQueueTask>()
            {
                @Override
                public IQueueTask call()
                {
                    try
                    {
                        controller.onTaskTimeout(queue, task);
                    }
                    catch (final Exception e)
                    {
                    }
                    return task;
                }
            }).get(7, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
    }
    
    public void executeOnTaskStopExecuter(final QueueWorker worker, final IQueueTask task)
    {
        this.executorService.execute(new Runnable()
        {
            @Override
            public void run()
            {
                if (worker.isAlive() && (task instanceof final IOnTaskStop taskStop))
                
                {
                    long number = 0L;
                    long moreTimeUntilNow = 0L;
                    long moreTime;
                    
                    while (worker.isAlive() && ((moreTime = taskStop.requestForMoreLifeTime(number, moreTimeUntilNow, worker.getWorkerWrapper())) > 0))
                    {
                        try
                        {
                            Thread.sleep(moreTime);
                        }
                        catch (final InterruptedException ex)
                        {
                            Thread.currentThread().interrupt();
                            break;
                        }
                        number++;
                        moreTimeUntilNow += moreTime;
                    }
                }
                // interrupt if still alive
                if (worker.isAlive())
                {
                    worker.interrupt();
                }
            }
        });
    }
    
    public void executeOnQueueDetach(final IOnQueueDetach onQueueDetach, final IQueue queue)
    {
        try
        {
            this.executorService.submit(new Callable<IQueue>()
            {
                @Override
                public IQueue call()
                {
                    try
                    {
                        onQueueDetach.onQueueDetach(queue);
                    }
                    catch (final Exception e)
                    {
                    }
                    return queue;
                }
            }).get(3, TimeUnit.SECONDS);
        }
        catch (final Exception e)
        {
        }
    }
    
    public Future<IQueueEventResult> createFutureOfScheduleResult(final QueueEventResultImpl scheduleResult)
    {
        final Callable<IQueueEventResult> call = new Callable<IQueueEventResult>()
        {
            @Override
            public IQueueEventResult call() throws Exception
            {
                scheduleResult.waitForProcessingIsFinished();
                return scheduleResult;
            }
            
        };
        return this.executorService.submit(call);
    }
    
    public void onConfigurationModify(final QueueImpl queue, final String... attributes)
    {
        try
        {
            getMetrics().meter(IMetrics.METRICS_ON_CONFIGURATION_MODIFY).mark();
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "mark metric on-configuration-modify", e);
        }
        
        ITimer.Context timerContext = null;
        try
        {
            timerContext = getMetrics().timer(IMetrics.METRICS_ON_CONFIGURATION_MODIFY).time();
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "metric timer on-configuration-modify", e);
        }
        
        final QueueBindingModifyFlags modifyFlags = new QueueBindingModifyFlags();
        
        try
        {
            final Set<ControllerContainer> matchedControllerContainer = this.configurationPropertyBindingRegistry.getControllerContainer(attributes);
            if (matchedControllerContainer != null)
            {
                this.controllerListReadLock.lock(); // TODO required ?
                try
                {
                    
                    for (final ControllerContainer controllerContainer : matchedControllerContainer)
                    {
                        modifyFlags.reset();
                        
                        try
                        {
                            queue.checkForController(controllerContainer, modifyFlags);
                        }
                        catch (final Exception e)
                        {
                            log(LogService.LOG_ERROR, "check queue binding for controller by configuration filter on queue configuration modify", e);
                        }
                    }
                    
                    try
                    {
                        getMetrics().histogram(IMetrics.METRICS_ON_CONFIGURATION_MODIFY, IMetrics.METRICS_EVENT_CONTROLLER, IMetrics.METRICS_MATCH_CHECK).update(this.controllerList.size());
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "metric histogram on-configuration-modify", e);
                    }
                }
                finally
                {
                    this.controllerListReadLock.unlock();
                }
            }
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "check queue binding for controller by configuration filter on queue configuration modify", e);
        }
        
        try
        {
            final Set<ServiceContainer> matchedServiceContainer = this.configurationPropertyBindingRegistry.getServiceContainer(attributes);
            if (matchedServiceContainer != null)
            {
                this.serviceListReadLock.lock(); // TODO required?
                try
                {
                    for (final ServiceContainer serviceContainer : matchedServiceContainer)
                    {
                        modifyFlags.reset();
                        try
                        {
                            queue.checkForService(serviceContainer, modifyFlags);
                        }
                        catch (final Exception e)
                        {
                            log(LogService.LOG_ERROR, "check queue binding for services by configuration filter on queue configuration modify", e);
                        }
                    }
                    
                    try
                    {
                        getMetrics().histogram(IMetrics.METRICS_ON_CONFIGURATION_MODIFY, IMetrics.METRICS_SERVICE, IMetrics.METRICS_MATCH_CHECK).update(this.serviceList.size());
                    }
                    catch (final Exception e)
                    {
                        log(LogService.LOG_ERROR, "metric histogram on-configuration-modify", e);
                    }
                }
                finally
                {
                    this.serviceListReadLock.unlock();
                }
            }
        }
        catch (final Exception e)
        {
            log(LogService.LOG_ERROR, "check queue binding for services by configuration filter on queue configuration modify", e);
        }
        
        if (timerContext != null)
        {
            try
            {
                timerContext.stop();
            }
            catch (final Exception e)
            {
            }
        }
        
        if (queue.getControllerSize() < 1)
        {
            checkControllerForQueue(queue);
        }
    }
    
    @Override
    public IPropertyBlock getPropertyBlock()
    {
        return this.propertyBlock;
    }
    
    @SuppressWarnings("unchecked")
    private List<String> getQueueIdsFromServiceProperties(final Map<String, ?> properties)
    {
        List<String> queueIdList = null;
        if (properties.get(EventDispatcherConstants.PROPERTY_QUEUE_ID) instanceof String)
        {
            queueIdList = new ArrayList<String>();
            queueIdList.add((String) properties.get(EventDispatcherConstants.PROPERTY_QUEUE_ID));
        }
        else if (properties.get(EventDispatcherConstants.PROPERTY_QUEUE_ID) instanceof String[])
        {
            queueIdList = new ArrayList<String>(Arrays.asList((String[]) properties.get(EventDispatcherConstants.PROPERTY_QUEUE_ID)));
        }
        else if (properties.get(EventDispatcherConstants.PROPERTY_QUEUE_ID) instanceof Collection<?>)
        {
            queueIdList = new ArrayList<String>((Collection<String>) properties.get(EventDispatcherConstants.PROPERTY_QUEUE_ID));
        }
        
        return queueIdList;
    }
    
    @SuppressWarnings("unchecked")
    private List<String> getQueueConfigurationFilterListFromServiceProperties(final Map<String, ?> properties)
    {
        List<String> queueConfigurationFilterList = null;
        if (properties.get(EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER) instanceof String)
        {
            queueConfigurationFilterList = new ArrayList<String>();
            queueConfigurationFilterList.add((String) properties.get(EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER));
        }
        else if (properties.get(EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER) instanceof String[])
        {
            queueConfigurationFilterList = new ArrayList<String>(Arrays.asList((String[]) properties.get(EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER)));
        }
        else if (properties.get(EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER) instanceof Collection<?>)
        {
            queueConfigurationFilterList = new ArrayList<String>((Collection<String>) properties.get(EventDispatcherConstants.PROPERTY_QUEUE_MATCH_FILTER));
        }
        return queueConfigurationFilterList;
    }
    
    private Boolean getDisableMetricsFromServiceProperties(final Map<String, ?> properties)
    {
        final Object disableMetricsProperty = properties.get(EventDispatcherConstants.PROPERTY_DISABLE_METRICS);
        if (disableMetricsProperty != null)
        {
            if (disableMetricsProperty instanceof Boolean)
            {
                return (Boolean) disableMetricsProperty;
            }
            else if (disableMetricsProperty instanceof String)
            {
                return ((String) disableMetricsProperty).equalsIgnoreCase("true");
            }
            else
            {
                return disableMetricsProperty.toString().equalsIgnoreCase("true");
            }
        }
        return null;
    }
    
    private long getMillis(final Object property, final long defaultValue)
    {
        if (property == null)
        {
            return defaultValue;
        }
        if (property instanceof String)
        {
            return Long.parseLong(((String) property).trim());
        }
        if (property instanceof Integer)
        {
            return (long) ((Integer) property);
        }
        return (Long) property;
    }
    
    private class ScheduledController
    {
        IQueueController queueController;
        ServiceReference<IQueueController> serviceReference;
        Map<String, ?> properties;
    }
    
    private class ScheduledService
    {
        IQueueService queueService;
        ServiceReference<IQueueController> serviceReference;
        Map<String, ?> properties;
    }
}

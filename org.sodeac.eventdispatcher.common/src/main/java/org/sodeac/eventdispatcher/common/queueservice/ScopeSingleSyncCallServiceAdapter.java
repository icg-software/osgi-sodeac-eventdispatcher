package org.sodeac.eventdispatcher.common.queueservice;

import java.util.concurrent.Exchanger;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.sodeac.eventdispatcher.api.IQueue;

public class ScopeSingleSyncCallServiceAdapter<T>
{
    private Exchanger<T> exchanger = null;
    private final long defaultTimeout;
    private final TimeUnit defaultUnit;
    private IQueue queue;
    private T value;

    protected IQueue getQueue()
    {
        return this.queue;
    }

    protected T getValue()
    {
        return this.value;
    }

    protected Exchanger<T> getExchanger()
    {
        return this.exchanger;
    }

    protected void setQueue(final IQueue queue)
    {
        this.queue = queue;
    }

    public ScopeSingleSyncCallServiceAdapter(final long defaultTimeout, final TimeUnit defaultUnit)
    {
        super();
        this.exchanger = new Exchanger<T>();
        this.defaultTimeout = defaultTimeout;
        this.defaultUnit = defaultUnit;
    }

    public void publishResult(final T value)
    {
        this.value = value;
        if(this.queue != null)
        {
            this.queue.rescheduleTask(ScopeSingleSyncCallService.SERVICE_ID, System.currentTimeMillis(), -1, -1);
        }
    }

    public T waitForResult(final long timeout, final TimeUnit unit) throws InterruptedException, TimeoutException
    {
        return this.exchanger.exchange
                                     (
                                             null,
                                             (timeout < 1L) ? this.defaultTimeout : timeout,
                                             ((timeout < 1L) || (unit == null)) ? this.defaultUnit : unit
                                     );
    }
}

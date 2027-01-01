package com.pulsenet.support;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;

/** Counts prepared statements of JPA and JDBC alike by wrapping the connection pool. */
@TestConfiguration(proxyBeanMethods = false)
public class StatementCounter implements BeanPostProcessor {

  private final ThreadLocal<AtomicInteger> current = new ThreadLocal<>();

  /** Number of statements the calling thread prepares while running the action. */
  public int during(Supplier<?> action) {
    AtomicInteger counter = new AtomicInteger();
    current.set(counter);
    try {
      action.get();
      return counter.get();
    } finally {
      current.remove();
    }
  }

  @Override
  public Object postProcessAfterInitialization(Object bean, String beanName) {
    return bean instanceof DataSource dataSource
        ? wrap(DataSource.class, dataSource, "getConnection")
        : bean;
  }

  private <T> T wrap(Class<T> type, T target, String interesting) {
    InvocationHandler handler =
        (proxy, method, args) -> {
          try {
            if (method.getName().equals("unwrap") || method.getName().equals("isWrapperFor")) {
              Class<?> wanted = (Class<?>) args[0];
              if (wanted.isInstance(target)) {
                return method.getName().equals("unwrap") ? target : Boolean.TRUE;
              }
            }
            Object result = method.invoke(target, args);
            if (method.getName().equals(interesting)) {
              if (result instanceof Connection connection) {
                return wrap(Connection.class, connection, "prepareStatement");
              }
              AtomicInteger counter = current.get();
              if (counter != null) {
                counter.incrementAndGet();
              }
            }
            return result;
          } catch (InvocationTargetException e) {
            throw e.getCause();
          }
        };
    // AutoCloseable lets Spring close the real pool when the context stops.
    Class<?>[] types =
        target instanceof AutoCloseable && !(target instanceof Connection)
            ? new Class<?>[] {type, AutoCloseable.class}
            : new Class<?>[] {type};
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), types, handler));
  }
}

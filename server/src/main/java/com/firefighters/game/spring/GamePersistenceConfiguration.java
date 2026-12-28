package com.firefighters.game.spring;

import com.firefighters.setup.impl.GameOptionsSerde;
import com.firefighters.setup.RuleOptions;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.relational.core.dialect.Dialect;

/** Registers binary override converters while retaining dialect-specific JDBC conversions. */
@Configuration(proxyBeanMethods = false)
public class GamePersistenceConfiguration {
    @Bean
    JdbcCustomConversions jdbcCustomConversions(Dialect dialect, GameOptionsSerde storage) {
        return JdbcCustomConversions.of(dialect, List.of(new ConfigWriter(storage), new ConfigReader(storage)));
    }

    @WritingConverter
    private record ConfigWriter(GameOptionsSerde storage) implements Converter<RuleOptions, byte[]> {
        @Override public byte[] convert(RuleOptions source) { return storage.write(source); }
    }

    @ReadingConverter
    private record ConfigReader(GameOptionsSerde storage) implements Converter<byte[], RuleOptions> {
        @Override public RuleOptions convert(byte[] source) { return storage.read(source); }
    }
}

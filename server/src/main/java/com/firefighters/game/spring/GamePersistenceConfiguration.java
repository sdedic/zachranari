package com.firefighters.game.spring;

import com.firefighters.game.impl.GameConfigStorage;
import com.firefighters.setup.GameConfig;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.relational.core.dialect.Dialect;

/** Registers binary configuration converters while retaining dialect-specific JDBC conversions. */
@Configuration(proxyBeanMethods = false)
public class GamePersistenceConfiguration {
    @Bean
    JdbcCustomConversions jdbcCustomConversions(Dialect dialect, GameConfigStorage storage) {
        return JdbcCustomConversions.of(dialect, List.of(new ConfigWriter(storage), new ConfigReader(storage)));
    }

    @WritingConverter
    private record ConfigWriter(GameConfigStorage storage) implements Converter<GameConfig, byte[]> {
        @Override public byte[] convert(GameConfig source) { return storage.write(source); }
    }

    @ReadingConverter
    private record ConfigReader(GameConfigStorage storage) implements Converter<byte[], GameConfig> {
        @Override public GameConfig convert(byte[] source) { return storage.read(source); }
    }
}

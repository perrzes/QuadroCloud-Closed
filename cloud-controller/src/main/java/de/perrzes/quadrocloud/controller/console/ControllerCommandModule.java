package de.perrzes.quadrocloud.controller.console;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import java.util.List;

public final class ControllerCommandModule extends AbstractModule {
    @Override
    protected void configure() {
        Multibinder<ConsoleCommand> commands =
                Multibinder.newSetBinder(binder(), ConsoleCommand.class);
        for (Class<? extends ConsoleCommand> command :
                List.of(
                        StatusCommand.class,
                        GroupsCommand.class,
                        StartCommand.class,
                        StopCommand.class,
                        RestartCommand.class,
                        ExecuteCommand.class,
                        ScreenCommand.class,
                        ReloadCommand.class,
                        CreateCommand.class,
                        SetCommand.class,
                        DeployCommand.class,
                        PackCommand.class,
                        DatabaseCommand.class,
                        MaintenanceCommand.class,
                        ShutdownCommand.class)) {
            commands.addBinding().to(command);
        }
    }
}

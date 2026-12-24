package cn.miststar.harness.suite;

import cn.miststar.harness.ClientSpec;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import cn.miststar.harness.Suite;

/** Voyages between the worlds and what the worlds do to a traveller, from each of the two ways to start. */
public final class TravelSuite implements Suite {
    @Override
    public String name() {
        return "travel";
    }

    @Override
    public void run(Stage stage) {
        try (var client = stage.start(ClientSpec.named("client"))) {
            try (var server = stage.start(ServerSpec.named("ordinary-server").withProperty("difficulty", "peaceful"))) {
                new OrdinaryStart(stage, Traveller.join(server, client)).run();
                client.leave();
            }
            try (var server = stage.start(ServerSpec.named("star-server").withProperty("level-type", "miststar:mist_star").withProperty("difficulty", "peaceful"))) {
                new StarStart(stage, Traveller.join(server, client)).run();
                client.leave();
            }
        }
        try (var client = stage.start(ClientSpec.named("admin-client").withAdminFeather())) {
            new AdminVoyages(stage, client).run();
        }
    }
}

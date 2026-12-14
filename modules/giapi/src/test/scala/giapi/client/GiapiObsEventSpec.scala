// Copyright (c) 2016-2026 Association of Universities for Research in Astronomy, Inc. (AURA)
// For license information see LICENSE or https://opensource.org/licenses/BSD-3-Clause

package giapi.client

import cats.effect.IO
import cats.syntax.all.*
import edu.gemini.aspen.giapi.data.ObservationEvent
import edu.gemini.aspen.giapi.util.jms.JmsKeys
import munit.CatsEffectSuite
import org.apache.activemq.ActiveMQConnectionFactory
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.slf4j.Slf4jFactory

import javax.jms.Session
import scala.concurrent.duration.*

final class GiapiObsEventSpec extends CatsEffectSuite:

  given LoggerFactory[IO] = Slf4jFactory.create[IO]

  def publish(amqUrl: String, events: List[Map[String, String]]): IO[Unit] = IO.blocking:
    val connection = new ActiveMQConnectionFactory(amqUrl).createConnection()
    try {
      val session  = connection.createSession(false, Session.AUTO_ACKNOWLEDGE)
      val producer =
        session.createProducer(session.createTopic(JmsKeys.GMP_DATA_OBSEVENT_DESTINATION))
      events.foreach { props =>
        val m = session.createMessage()
        props.foreach { case (k, v) => m.setStringProperty(k, v) }
        producer.send(m)
      }
    } finally connection.close()

  def event(name: String, file: String, label: Option[String]): Map[String, String] =
    Map(JmsKeys.GMP_DATA_OBSEVENT_NAME -> name, JmsKeys.GMP_DATA_OBSEVENT_FILENAME -> file) ++
      label.map("OBSEVENT_DATALABEL" -> _)

  test("Events published right after the subscription are read, bad ones are dropped"):
    val url = GmpStatus.amqUrl("obsevents1")
    Giapi
      .giapiConnection[IO]("obsevents", url, Nil)
      .newGiapiConnection
      .flatMap(_.obsEvents)
      .use { events =>
        publish(
          url,
          List(
            event("OBS_START_ACQ", "file1", "label1".some),
            event("NOT_AN_EVENT", "file2", none),
            event("OBS_END_ACQ", "file3", none),
            Map(JmsKeys.GMP_DATA_OBSEVENT_NAME -> "OBS_PREP"),
            event("OBS_END_DSET_WRITE", "file4", "  ".some)
          )
        ) *> events.take(3).compile.toList.timeout(5.seconds)
      }
      .map(
        assertEquals(
          _,
          List(
            ObsEvent(ObservationEvent.OBS_START_ACQ, "file1", "label1"),
            ObsEvent(ObservationEvent.OBS_END_ACQ, "file3", "file3"),
            ObsEvent(ObservationEvent.OBS_END_DSET_WRITE, "file4", "file4")
          )
        )
      )

  test("Simulated connection has no events"):
    Giapi
      .simulatedGiapiConnection[IO]
      .newGiapiConnection
      .flatMap(_.obsEvents)
      .use(_.compile.toList)
      .map(assertEquals(_, Nil))
